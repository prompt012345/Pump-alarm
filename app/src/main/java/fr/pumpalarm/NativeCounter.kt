package fr.pumpalarm

/**
 * Rust handles the repetition state machine. Camera/pose acquisition stays in Kotlin
 * because CameraX and ML Kit are Android APIs.
 */
object NativeCounter {
    init { System.loadLibrary("pump_counter") }
    external fun reset()
    external fun processElbowAngle(angleDegrees: Float): Int
}
