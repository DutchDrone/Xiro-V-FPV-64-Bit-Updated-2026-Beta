package nl.xiro.xplorerv.vision

import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MediaPipeKeepRobolectricTest {
    @Test
    fun mediapipeRuntimeClassesAreLoadable() {
        listOf(
            "com.google.mediapipe.tasks.core.BaseOptions",
            "com.google.mediapipe.tasks.vision.objectdetector.ObjectDetector",
            "com.google.mediapipe.tasks.vision.objectdetector.ObjectDetector\$ObjectDetectorOptions",
            "com.google.mediapipe.framework.image.BitmapImageBuilder",
            "com.google.mediapipe.framework.image.MPImage",
            "com.google.mediapipe.tasks.vision.core.RunningMode",
            "com.google.mediapipe.formats.proto.DetectionProto\$Detection",
            "com.google.mediapipe.formats.proto.ClassificationProto\$Classification",
            "com.google.mediapipe.formats.proto.LocationDataProto\$LocationData",
            "com.google.protobuf.GeneratedMessageLite",
            "com.google.mediapipe.framework.Graph",
            "com.google.common.flogger.FluentLogger",
        ).forEach { name ->
            assertNotNull(name, Class.forName(name, false, javaClass.classLoader))
        }
    }
}
