package io.github.axis75.prowlcat

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.random.Random

/**
 * Renders the store-listing images (F-Droid / IzzyOnDroid fastlane layout) from the app's own drawing and
 * behaviour code. Only runs on request:
 *   ./gradlew testDebugUnitTest --tests '*StoreListingRender*' -PrenderStore
 * Writes fastlane/metadata/android/en-US/images/{icon.png, featureGraphic.png, phoneScreenshots/N.png}.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class StoreListingRender {
    private val images = File(System.getProperty("storeImagesDir") ?: "build/store-images")
    private val bg = Color.rgb(0xF4, 0xF1, 0xEC)

    private fun save(bmp: Bitmap, f: File) {
        f.parentFile?.mkdirs()
        f.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        println("STORE wrote ${f.relativeTo(images.parentFile ?: images)} ${bmp.width}x${bmp.height}")
    }

    @Test fun icon() {
        assumeTrue(System.getProperty("renderStore") == "true")
        val size = 512
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888); val c = Canvas(bmp)
        val tile = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(0xFD, 0xE7, 0xCC) }
        c.drawRoundRect(RectF(0f, 0f, size.toFloat(), size.toFloat()), 112f, 112f, tile)
        val d = 7.2f
        val b = PetBrain(d, Species.CAT, Random(1)); val p = PetPainter.forSpecies(d, b, Random(2))
        b.x = size / 2f - 6f; b.y = size * 0.80f; b.facing = 1f
        b.debugSetPose(Pose.SIT, 0.5f)
        p.drawPet(c)
        save(bmp, File(images, "icon.png"))
    }

    @Test fun featureGraphic() {
        assumeTrue(System.getProperty("renderStore") == "true")
        val w = 1024; val h = 500
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); val c = Canvas(bmp)
        c.drawColor(bg)
        val title = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(0x2A, 0x22, 0x20); textSize = 92f; isFakeBoldText = true }
        val sub = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(0x6A, 0x60, 0x58); textSize = 36f }
        c.drawText("ProwlCat", 56f, 118f, title)
        c.drawText("A little pet that lives on your screen", 60f, 170f, sub)
        val shelf = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(0xD9, 0xCF, 0xC0) }
        val floorY = 430f
        c.drawRoundRect(RectF(40f, floorY, w - 40f, floorY + 14f), 7f, 7f, shelf)
        val d = 3.6f
        val poses = listOf(Pose.SIT to 0, Pose.SPECIAL to 0, Pose.SIT to 0, Pose.SPECIAL to 1, Pose.SPECIAL to 0)
        Species.ALL.forEachIndexed { i, sp ->
            val b = PetBrain(d, sp, Random(10 + i)); val p = PetPainter.forSpecies(d, b, Random(20 + i))
            b.x = 132f + i * 190f; b.y = floorY; b.facing = if (i % 2 == 0) 1f else -1f
            val (pose, s) = poses[i]
            b.debugSetPose(pose, 0.45f, s, seed = 4)
            p.drawPet(c)
        }
        save(bmp, File(images, "featureGraphic.png"))
    }

    /** One screenshot per pet, each at a moment showing what makes it different. */
    @Test fun phoneScreenshots() {
        assumeTrue(System.getProperty("renderStore") == "true")
        val scene = MockPhoneScene()
        val scale = 3f                                         // 360x600 → 1080x1800
        val wanted: Map<String, (PetBrain) -> Boolean> = mapOf(
            "cat" to { b -> b.pose == Pose.PIN && b.poseTime > 0.2f },
            "dog" to { b -> b.pose == Pose.CARRY && b.poseTime > 0.4f },
            "otter" to { b -> b.pose == Pose.SPECIAL && b.special == 0 && b.poseTime > 1.0f },
            "owl" to { b -> b.pose == Pose.JUMP && b.jumpProgress() in 0.3f..0.5f },
            "parrot" to { b -> b.pose == Pose.SPECIAL && b.special == 1 && b.poseTime > 0.5f },
        )
        Species.ALL.forEachIndexed { i, sp ->
            val want = wanted.getValue(sp.id)
            var done = false
            for (seed in 1..40) {
                val brain = PetBrain(scene.dp, sp, Random(seed))
                val painter = PetPainter.forSpecies(scene.dp, brain, Random(seed + 1))
                brain.x = scene.sw / 2f; brain.y = scene.sh / 2f
                brain.updateLedges(scene.ledges, scene.sw.toFloat(), scene.sh.toFloat())
                val dt = 1f / 60f
                for (f in 0 until 60 * 300) {
                    brain.update(dt); painter.tick(dt)
                    if (f > 60 * 5 && want(brain)) {
                        val bmp = Bitmap.createBitmap((scene.sw * scale).toInt(), (scene.sh * scale).toInt(), Bitmap.Config.ARGB_8888)
                        val c = Canvas(bmp); c.scale(scale, scale)
                        scene.draw(c)
                        brain.prop?.let { painter.drawProp(c, it) }
                        painter.drawPet(c)
                        save(bmp, File(images, "phoneScreenshots/${i + 1}.png"))
                        done = true; break
                    }
                }
                if (done) break
            }
            check(done) { "no suitable moment found for ${sp.id}" }
        }
    }
}
