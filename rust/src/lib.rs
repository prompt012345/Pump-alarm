use jni::objects::{JClass, JObject};
use jni::sys::{jfloat, jint};
use jni::JNIEnv;
use std::sync::atomic::{AtomicBool, AtomicI32, Ordering};

static IS_DOWN: AtomicBool = AtomicBool::new(false);
static COUNT: AtomicI32 = AtomicI32::new(0);

#[no_mangle]
pub extern "system" fn Java_fr_pumpalarm_NativeCounter_reset(
    _env: JNIEnv,
    _class: JClass,
) {
    IS_DOWN.store(false, Ordering::SeqCst);
    COUNT.store(0, Ordering::SeqCst);
}

#[no_mangle]
pub extern "system" fn Java_fr_pumpalarm_NativeCounter_processElbowAngle(
    _env: JNIEnv,
    _class: JClass,
    angle: jfloat,
) -> jint {
    // Basic elbow-angle state machine. A full repetition is a controlled
    // bend (below 95 degrees) followed by extension (above 155 degrees).
    if !angle.is_finite() || !(20.0..=180.0).contains(&angle) {
        return COUNT.load(Ordering::SeqCst);
    }
    if angle < 95.0 {
        IS_DOWN.store(true, Ordering::SeqCst);
    } else if angle > 155.0 && IS_DOWN.swap(false, Ordering::SeqCst) {
        COUNT.fetch_add(1, Ordering::SeqCst);
    }
    COUNT.load(Ordering::SeqCst)
}
