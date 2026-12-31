//! JNI bridge between `dev.jewel.voicetotext.asr.NativeAsr` and tinyasr.
//!
//! Handles are raw pointers passed to Kotlin as `long`. Kotlin makes every call from one thread and uses each handle
//! only between the call that created it and the one that frees it.

mod cpu;
mod session;

use std::sync::Arc;

use jni::JNIEnv;
use jni::objects::{JClass, JFloatArray, JString};
use jni::sys::{jint, jlong, jstring};
use tinyasr::Models;

use session::LiveSession;

fn throw(env: &mut JNIEnv, msg: &str) {
    // Fails only if an exception is already pending, which then reaches Kotlin instead.
    let _ = env.throw_new("java/io/IOException", msg);
}

fn load(env: &mut JNIEnv, asr: &JString, vad: &JString, para: &JString) -> Result<Models, String> {
    let mut path = |s: &JString| env.get_string(s).map(String::from).map_err(|e| e.to_string());
    let (asr, vad, para) = (path(asr)?, path(vad)?, path(para)?);
    let mut models = Models::load_file(asr, vad)?;
    models.set_para_file(Some(para.as_ref()))?;
    models.set_threads(cpu::pin_to_big_cores().max(1));
    Ok(models)
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_dev_jewel_voicetotext_asr_NativeAsr_loadModels(
    mut env: JNIEnv,
    _: JClass,
    asr: JString,
    vad: JString,
    para: JString,
) -> jlong {
    match load(&mut env, &asr, &vad, &para) {
        Ok(models) => Box::into_raw(Box::new(Arc::new(models))) as jlong,
        Err(e) => {
            throw(&mut env, &e);
            0
        }
    }
}

/// Sessions still open keep the models alive until they are freed too.
#[unsafe(no_mangle)]
pub extern "system" fn Java_dev_jewel_voicetotext_asr_NativeAsr_freeModels(_: JNIEnv, _: JClass, models: jlong) {
    // SAFETY: a handle from loadModels, not used again.
    drop(unsafe { Box::from_raw(models as *mut Arc<Models>) });
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_dev_jewel_voicetotext_asr_NativeAsr_startSession(
    mut env: JNIEnv,
    _: JClass,
    models: jlong,
    lang: JString,
) -> jlong {
    // SAFETY: a live handle from loadModels.
    let models = unsafe { &*(models as *const Arc<Models>) };
    let session = env
        .get_string(&lang)
        .map_err(|e| e.to_string())
        .and_then(|lang| LiveSession::new(models.clone(), &String::from(lang), cpu::is_slow()));
    match session {
        Ok(s) => Box::into_raw(Box::new(s)) as jlong,
        Err(e) => {
            throw(&mut env, &e);
            0
        }
    }
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_dev_jewel_voicetotext_asr_NativeAsr_push(
    env: JNIEnv,
    _: JClass,
    session: jlong,
    pcm: JFloatArray,
    count: jint,
) {
    // SAFETY: a live handle from startSession.
    let session = unsafe { &mut *(session as *mut LiveSession) };
    let mut buf = vec![0f32; count.max(0) as usize];
    // An out-of-range count leaves an ArrayIndexOutOfBoundsException pending for Kotlin.
    if env.get_float_array_region(&pcm, 0, &mut buf).is_ok() {
        session.push(&buf);
    }
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_dev_jewel_voicetotext_asr_NativeAsr_finish(_: JNIEnv, _: JClass, session: jlong) {
    // SAFETY: a live handle from startSession.
    unsafe { &mut *(session as *mut LiveSession) }.finish();
}

fn to_java(env: &JNIEnv, s: &str) -> jstring {
    env.new_string(s).map_or(std::ptr::null_mut(), |s| s.into_raw())
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_dev_jewel_voicetotext_asr_NativeAsr_finalText(env: JNIEnv, _: JClass, session: jlong) -> jstring {
    // SAFETY: a live handle from startSession.
    to_java(&env, unsafe { &*(session as *const LiveSession) }.final_text())
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_dev_jewel_voicetotext_asr_NativeAsr_partialText(env: JNIEnv, _: JClass, session: jlong) -> jstring {
    // SAFETY: a live handle from startSession.
    to_java(&env, unsafe { &*(session as *const LiveSession) }.partial_text())
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_dev_jewel_voicetotext_asr_NativeAsr_freeSession(_: JNIEnv, _: JClass, session: jlong) {
    // SAFETY: a handle from startSession, not used again.
    drop(unsafe { Box::from_raw(session as *mut LiveSession) });
}
