use jni::objects::{JClass, JFloatArray, JString};
use jni::sys::{jboolean, jint, jlong, jstring, JNI_FALSE};
use jni::JNIEnv;
use std::ffi::{c_char, c_double, c_float, c_int, c_void, CStr, CString};
use std::sync::OnceLock;
use std::time::Instant;

// Force-link tinyasr C API symbols into our cdylib.
pub use tinyasr;

unsafe extern "C" {
    fn tinyasr_version() -> u32;
    fn tinyasr_load_file(
        asr_path: *const c_char,
        vad_path: *const c_char,
        err: *mut c_char,
        err_len: usize,
    ) -> *mut c_void;
    fn tinyasr_set_para_file(
        m: *mut c_void,
        para_path: *const c_char,
        err: *mut c_char,
        err_len: usize,
    ) -> c_int;
    fn tinyasr_free(m: *mut c_void);
    fn tinyasr_set_threads(m: *mut c_void, threads: u32);
    fn tinyasr_lang_count(m: *const c_void) -> u32;
    fn tinyasr_lang(m: *const c_void, i: u32) -> *const c_char;

    fn tinyasr_session_new(
        m: *const c_void,
        lang: *const c_char,
        clock: Option<extern "C" fn() -> c_double>,
        beam: u32,
        low_cpu: c_int,
        err: *mut c_char,
        err_len: usize,
    ) -> *mut c_void;
    fn tinyasr_session_push(s: *mut c_void, pcm: *const c_float, n: usize) -> *const c_char;
    fn tinyasr_session_finish(s: *mut c_void) -> *const c_char;
    fn tinyasr_session_free(s: *mut c_void);

    fn tinyasr_file_new(
        m: *const c_void,
        lang: *const c_char,
        beam: u32,
        err: *mut c_char,
        err_len: usize,
    ) -> *mut c_void;
    fn tinyasr_file_push(f: *mut c_void, pcm: *const c_float, n: usize);
    fn tinyasr_file_finish(f: *mut c_void);
    fn tinyasr_file_next(f: *mut c_void) -> *const c_char;
    fn tinyasr_file_free(f: *mut c_void);

    fn tinylid_load(model: *const u8, len: usize) -> *mut c_void;
    fn tinylid_free(m: *mut c_void);
    fn tinylid_set_threads(m: *mut c_void, threads: u32);
    fn tinylid_set_vad(m: *mut c_void, vad: *const u8, len: usize) -> c_int;
    fn tinylid_detect(
        m: *const c_void,
        audio: *const c_float,
        n: usize,
        candidates: *const c_char,
        lang_out: *mut c_char,
        lang_len: usize,
        p_out: *mut c_float,
    ) -> i32;
}

static CLOCK_START: OnceLock<Instant> = OnceLock::new();

extern "C" fn monotonic_clock() -> c_double {
    let start = CLOCK_START.get_or_init(Instant::now);
    start.elapsed().as_secs_f64()
}

fn c_err_to_string(buf: &[u8]) -> String {
    let nul = buf.iter().position(|&b| b == 0).unwrap_or(buf.len());
    String::from_utf8_lossy(&buf[..nul]).into_owned()
}

fn read_cstr(ptr: *const c_char) -> String {
    if ptr.is_null() {
        return String::new();
    }
    unsafe { CStr::from_ptr(ptr).to_string_lossy().into_owned() }
}

fn json_escape(s: &str) -> String {
    let mut out = String::with_capacity(s.len() + 2);
    out.push('"');
    for ch in s.chars() {
        match ch {
            '"' => out.push_str("\\\""),
            '\\' => out.push_str("\\\\"),
            '\n' => out.push_str("\\n"),
            '\r' => out.push_str("\\r"),
            '\t' => out.push_str("\\t"),
            c if (c as u32) < 0x20 => out.push_str(&format!("\\u{:04x}", c as u32)),
            c => out.push(c),
        }
    }
    out.push('"');
    out
}

fn throw_rt(env: &mut JNIEnv, msg: &str) {
    let _ = env.throw_new("java/lang/RuntimeException", msg);
}

fn new_jstr(env: &mut JNIEnv, s: &str) -> jstring {
    match env.new_string(s) {
        Ok(js) => js.into_raw(),
        Err(_) => std::ptr::null_mut(),
    }
}

fn get_str(env: &mut JNIEnv, s: &JString) -> Result<String, String> {
    env.get_string(s)
        .map(|js| js.into())
        .map_err(|e| format!("JNI string error: {e}"))
}

fn get_f32_vec(env: &JNIEnv, arr: &JFloatArray) -> Result<Vec<f32>, String> {
    let len = env
        .get_array_length(arr)
        .map_err(|e| format!("get_array_length: {e}"))? as usize;
    if len == 0 {
        return Ok(Vec::new());
    }
    let mut buf = vec![0f32; len];
    env.get_float_array_region(arr, 0, &mut buf)
        .map_err(|e| format!("get_float_array_region: {e}"))?;
    Ok(buf)
}

#[unsafe(no_mangle)]
pub extern "C" fn Java_com_umedjon_voicecalltj_tinyasr_TinyAsrNative_version(
    _env: JNIEnv,
    _cls: JClass,
) -> jint {
    unsafe { tinyasr_version() as jint }
}

#[unsafe(no_mangle)]
pub extern "C" fn Java_com_umedjon_voicecalltj_tinyasr_TinyAsrNative_loadModel(
    mut env: JNIEnv,
    _cls: JClass,
    asr_path: JString,
    vad_path: JString,
    para_path: JString,
    threads: jint,
) -> jlong {
    let asr = match get_str(&mut env, &asr_path).and_then(|s| CString::new(s).map_err(|e| e.to_string())) {
        Ok(c) => c,
        Err(e) => { throw_rt(&mut env, &e); return 0; }
    };
    let vad = match get_str(&mut env, &vad_path).and_then(|s| CString::new(s).map_err(|e| e.to_string())) {
        Ok(c) => c,
        Err(e) => { throw_rt(&mut env, &e); return 0; }
    };
    let para_str = get_str(&mut env, &para_path).unwrap_or_default();

    let mut err_buf = [0u8; 512];
    let m = unsafe {
        tinyasr_load_file(
            asr.as_ptr(),
            vad.as_ptr(),
            err_buf.as_mut_ptr() as *mut c_char,
            err_buf.len(),
        )
    };
    if m.is_null() {
        let msg = c_err_to_string(&err_buf);
        throw_rt(&mut env, if msg.is_empty() { "tinyasr_load_file failed" } else { &msg });
        return 0;
    }

    if !para_str.is_empty() {
        if let Ok(para_c) = CString::new(para_str) {
            let mut perr = [0u8; 256];
            unsafe {
                let _ = tinyasr_set_para_file(
                    m,
                    para_c.as_ptr(),
                    perr.as_mut_ptr() as *mut c_char,
                    perr.len(),
                );
            }
        }
    }

    if threads > 1 {
        unsafe { tinyasr_set_threads(m, threads as u32) };
    }
    m as jlong
}

#[unsafe(no_mangle)]
pub extern "C" fn Java_com_umedjon_voicecalltj_tinyasr_TinyAsrNative_freeModel(
    _env: JNIEnv,
    _cls: JClass,
    handle: jlong,
) {
    if handle != 0 {
        unsafe { tinyasr_free(handle as *mut c_void) };
    }
}

#[unsafe(no_mangle)]
pub extern "C" fn Java_com_umedjon_voicecalltj_tinyasr_TinyAsrNative_modelLangs(
    mut env: JNIEnv,
    _cls: JClass,
    handle: jlong,
) -> jstring {
    if handle == 0 {
        return new_jstr(&mut env, "[]");
    }
    let m = handle as *const c_void;
    let cnt = unsafe { tinyasr_lang_count(m) };
    let mut parts = Vec::with_capacity(cnt as usize);
    for i in 0..cnt {
        let code = read_cstr(unsafe { tinyasr_lang(m, i) });
        parts.push(json_escape(&code));
    }
    new_jstr(&mut env, &format!("[{}]", parts.join(",")))
}

#[unsafe(no_mangle)]
pub extern "C" fn Java_com_umedjon_voicecalltj_tinyasr_TinyAsrNative_loadLid(
    mut env: JNIEnv,
    _cls: JClass,
    lid_path: JString,
    vad_path: JString,
    threads: jint,
) -> jlong {
    let lid_p = match get_str(&mut env, &lid_path) {
        Ok(s) => s,
        Err(e) => { throw_rt(&mut env, &e); return 0; }
    };
    let vad_p = match get_str(&mut env, &vad_path) {
        Ok(s) => s,
        Err(e) => { throw_rt(&mut env, &e); return 0; }
    };
    let lid_bytes = match std::fs::read(&lid_p) {
        Ok(b) => b,
        Err(e) => { throw_rt(&mut env, &format!("read tinylid: {e}")); return 0; }
    };
    let vad_bytes = match std::fs::read(&vad_p) {
        Ok(b) => b,
        Err(e) => { throw_rt(&mut env, &format!("read vad: {e}")); return 0; }
    };
    let h = unsafe { tinylid_load(lid_bytes.as_ptr(), lid_bytes.len()) };
    if h.is_null() {
        throw_rt(&mut env, "tinylid_load failed");
        return 0;
    }
    let vrc = unsafe { tinylid_set_vad(h, vad_bytes.as_ptr(), vad_bytes.len()) };
    if vrc != 0 {
        unsafe { tinylid_free(h) };
        throw_rt(&mut env, &format!("tinylid_set_vad failed: {vrc}"));
        return 0;
    }
    if threads > 1 {
        unsafe { tinylid_set_threads(h, threads as u32) };
    }
    h as jlong
}

#[unsafe(no_mangle)]
pub extern "C" fn Java_com_umedjon_voicecalltj_tinyasr_TinyAsrNative_freeLid(
    _env: JNIEnv,
    _cls: JClass,
    handle: jlong,
) {
    if handle != 0 {
        unsafe { tinylid_free(handle as *mut c_void) };
    }
}

#[unsafe(no_mangle)]
pub extern "C" fn Java_com_umedjon_voicecalltj_tinyasr_TinyAsrNative_detectLanguage(
    mut env: JNIEnv,
    _cls: JClass,
    lid_handle: jlong,
    pcm_arr: JFloatArray,
    candidates: JString,
) -> jstring {
    if lid_handle == 0 {
        return new_jstr(&mut env, r#"{"ok":false,"lang":"","p":0}"#);
    }
    let pcm = match get_f32_vec(&env, &pcm_arr) {
        Ok(v) => v,
        Err(_) => return new_jstr(&mut env, r#"{"ok":false,"lang":"","p":0}"#),
    };
    if pcm.is_empty() {
        return new_jstr(&mut env, r#"{"ok":false,"lang":"","p":0}"#);
    }
    let cand_s = get_str(&mut env, &candidates).unwrap_or_default();
    let cand_c = CString::new(cand_s).unwrap_or_else(|_| CString::new("").unwrap());
    let mut lang_out = [0u8; 32];
    let mut prob: c_float = 0.0;
    let rc = unsafe {
        tinylid_detect(
            lid_handle as *const c_void,
            pcm.as_ptr(),
            pcm.len(),
            cand_c.as_ptr(),
            lang_out.as_mut_ptr() as *mut c_char,
            lang_out.len(),
            &mut prob,
        )
    };
    if rc == 1 {
        let lang = c_err_to_string(&lang_out);
        let json = format!(r#"{{"ok":true,"lang":{},"p":{:.6}}}"#, json_escape(&lang), prob);
        new_jstr(&mut env, &json)
    } else {
        new_jstr(&mut env, r#"{"ok":false,"lang":"","p":0}"#)
    }
}

#[unsafe(no_mangle)]
pub extern "C" fn Java_com_umedjon_voicecalltj_tinyasr_TinyAsrNative_createSession(
    mut env: JNIEnv,
    _cls: JClass,
    model_handle: jlong,
    lang: JString,
    beam: jint,
    low_cpu: jboolean,
) -> jlong {
    if model_handle == 0 {
        throw_rt(&mut env, "model handle is null");
        return 0;
    }
    let lang_c = match get_str(&mut env, &lang).and_then(|s| CString::new(s).map_err(|e| e.to_string())) {
        Ok(c) => c,
        Err(e) => { throw_rt(&mut env, &e); return 0; }
    };
    let mut err_buf = [0u8; 512];
    let low_i32: c_int = if low_cpu == JNI_FALSE { 0 } else { 1 };
    let beam_u32 = if beam > 0 { beam as u32 } else { 1 };
    let s = unsafe {
        tinyasr_session_new(
            model_handle as *const c_void,
            lang_c.as_ptr(),
            Some(monotonic_clock),
            beam_u32,
            low_i32,
            err_buf.as_mut_ptr() as *mut c_char,
            err_buf.len(),
        )
    };
    if s.is_null() {
        let msg = c_err_to_string(&err_buf);
        throw_rt(&mut env, if msg.is_empty() { "tinyasr_session_new failed" } else { &msg });
        return 0;
    }
    s as jlong
}

#[unsafe(no_mangle)]
pub extern "C" fn Java_com_umedjon_voicecalltj_tinyasr_TinyAsrNative_pushSession(
    mut env: JNIEnv,
    _cls: JClass,
    session_handle: jlong,
    pcm_arr: JFloatArray,
) -> jstring {
    if session_handle == 0 {
        return new_jstr(&mut env, "[]");
    }
    let pcm = match get_f32_vec(&env, &pcm_arr) {
        Ok(v) => v,
        Err(e) => { throw_rt(&mut env, &e); return std::ptr::null_mut(); }
    };
    if pcm.is_empty() {
        return new_jstr(&mut env, "[]");
    }
    let raw = unsafe { tinyasr_session_push(session_handle as *mut c_void, pcm.as_ptr(), pcm.len()) };
    let json = read_cstr(raw);
    new_jstr(&mut env, if json.is_empty() { "[]" } else { &json })
}

#[unsafe(no_mangle)]
pub extern "C" fn Java_com_umedjon_voicecalltj_tinyasr_TinyAsrNative_finishSession(
    mut env: JNIEnv,
    _cls: JClass,
    session_handle: jlong,
) -> jstring {
    if session_handle == 0 {
        return new_jstr(&mut env, "[]");
    }
    let raw = unsafe { tinyasr_session_finish(session_handle as *mut c_void) };
    let json = read_cstr(raw);
    new_jstr(&mut env, if json.is_empty() { "[]" } else { &json })
}

#[unsafe(no_mangle)]
pub extern "C" fn Java_com_umedjon_voicecalltj_tinyasr_TinyAsrNative_freeSession(
    _env: JNIEnv,
    _cls: JClass,
    session_handle: jlong,
) {
    if session_handle != 0 {
        unsafe { tinyasr_session_free(session_handle as *mut c_void) };
    }
}

#[unsafe(no_mangle)]
pub extern "C" fn Java_com_umedjon_voicecalltj_tinyasr_TinyAsrNative_transcribeFile(
    mut env: JNIEnv,
    _cls: JClass,
    model_handle: jlong,
    lang: JString,
    pcm_arr: JFloatArray,
    beam: jint,
) -> jstring {
    if model_handle == 0 {
        throw_rt(&mut env, "model handle is null");
        return std::ptr::null_mut();
    }
    let lang_c = match get_str(&mut env, &lang).and_then(|s| CString::new(s).map_err(|e| e.to_string())) {
        Ok(c) => c,
        Err(e) => { throw_rt(&mut env, &e); return std::ptr::null_mut(); }
    };
    let pcm = match get_f32_vec(&env, &pcm_arr) {
        Ok(v) => v,
        Err(e) => { throw_rt(&mut env, &e); return std::ptr::null_mut(); }
    };
    if pcm.is_empty() {
        return new_jstr(&mut env, "[]");
    }
    let mut err_buf = [0u8; 512];
    let beam_u32 = if beam > 0 { beam as u32 } else { 1 };
    let f = unsafe {
        tinyasr_file_new(
            model_handle as *const c_void,
            lang_c.as_ptr(),
            beam_u32,
            err_buf.as_mut_ptr() as *mut c_char,
            err_buf.len(),
        )
    };
    if f.is_null() {
        let msg = c_err_to_string(&err_buf);
        throw_rt(&mut env, if msg.is_empty() { "tinyasr_file_new failed" } else { &msg });
        return std::ptr::null_mut();
    }

    let mut pieces = Vec::<String>::new();
    let drain = |f_ptr: *mut c_void, out: &mut Vec<String>| loop {
        let r = unsafe { tinyasr_file_next(f_ptr) };
        if r.is_null() {
            break;
        }
        let s = read_cstr(r);
        let t = s.trim();
        if t.starts_with('[') && t.ends_with(']') && t.len() > 2 {
            out.push(t[1..t.len() - 1].to_string());
        }
    };

    for chunk in pcm.chunks(80_000) {
        unsafe { tinyasr_file_push(f, chunk.as_ptr(), chunk.len()) };
        drain(f, &mut pieces);
    }
    unsafe { tinyasr_file_finish(f) };
    drain(f, &mut pieces);
    unsafe { tinyasr_file_free(f) };

    new_jstr(&mut env, &format!("[{}]", pieces.join(",")))
}
