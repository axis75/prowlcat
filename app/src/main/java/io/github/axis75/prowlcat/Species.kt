package io.github.axis75.prowlcat

/** A species-specific action. Which animation it plays is up to that species' painter, by index. */
class Special(
    val name: String,
    val weight: Float,
    val minDur: Float, val maxDur: Float,
    /** Chance of dozing off straight afterwards (e.g. after making biscuits). */
    val sleepAfter: Float = 0f,
)

/**
 * Everything that differs between characters, apart from drawing. Distances are dp, speeds dp/s.
 * Behaviour weights are relative; an action that isn't possible at the moment falls back to sitting.
 */
class Species(
    val id: String,
    val label: String,
    val halfWidthDp: Float,
    val walkSpeedDp: Float,
    val runSpeedDp: Float,
    /** Flyers fly between ledges (and along them, instead of running), and flutter down instead of falling. */
    val flies: Boolean,
    val jumpDxDp: Float, val jumpUpDp: Float, val jumpDownDp: Float,
    val crouchTime: Float,
    val fallGravityScale: Float = 1f,
    val maxFallSpeedDp: Float = Float.MAX_VALUE,
    // relative weights of the generic behaviours
    val wJump: Float, val wWalk: Float, val wRun: Float, val wKnock: Float, val wSleep: Float, val wSit: Float,
    val sleepMin: Float, val sleepMax: Float,
    val specials: List<Special>,
    /** Prop kinds this species pushes off ledges (see PetPainter.drawProp). */
    val knockProps: List<Int> = emptyList(),
    /**
     * How far the drawing reaches above the feet / sideways from the centre in its ground poses (dp),
     * including floating effects (z's, hearts, notes). Measured by ExtentMeasureTest, which fails if a
     * drawing outgrows these. Used to keep a settled pet fully on screen.
     */
    val topExtentDp: Float,
    val sideExtentDp: Float,
    /** Stalks and pounces on a toy mouse (weight [wPounce]). */
    val pounces: Boolean = false, val wPounce: Float = 0f,
    /** Chases a rolling ball (weight [wChase]). */
    val chasesBall: Boolean = false, val wChase: Float = 0f,
) {
    companion object {
        val CAT = Species(
            "cat", "Cat", halfWidthDp = 22f, walkSpeedDp = 55f, runSpeedDp = 210f, flies = false,
            jumpDxDp = 260f, jumpUpDp = 450f, jumpDownDp = 600f, crouchTime = 0.35f,
            wJump = .28f, wWalk = .17f, wRun = .07f, wKnock = .10f, wSleep = .11f, wSit = .12f,
            sleepMin = 6f, sleepMax = 14f,
            specials = listOf(
                Special("make biscuits", .07f, 4f, 8f, sleepAfter = .5f),
                Special("bat at the air", .08f, 2.5f, 4.5f),
            ),
            knockProps = listOf(PROP_MUG, PROP_PLANT, PROP_YARN),
            topExtentDp = 55f, sideExtentDp = 35f,   // measured: biscuit hearts; running tail
            pounces = true, wPounce = .08f,
        )
        val DOG = Species(
            "dog", "Dog", halfWidthDp = 24f, walkSpeedDp = 65f, runSpeedDp = 240f, flies = false,
            jumpDxDp = 220f, jumpUpDp = 300f, jumpDownDp = 500f, crouchTime = 0.3f,
            wJump = .18f, wWalk = .18f, wRun = .12f, wKnock = .07f, wSleep = .10f, wSit = .06f,
            sleepMin = 8f, sleepMax = 16f,
            specials = listOf(
                Special("wag + pant", .12f, 3f, 6f),
                Special("dig", .07f, 3f, 5f),
                Special("scratch ear", .05f, 2f, 3.5f),
                Special("play bow", .07f, 2f, 3.5f),
            ),
            knockProps = listOf(PROP_BALL, PROP_BONE),
            topExtentDp = 45f, sideExtentDp = 39f,   // measured: scratching paw; play bow
            chasesBall = true, wChase = .09f,
        )
        val OTTER = Species(
            "otter", "Otter", halfWidthDp = 26f, walkSpeedDp = 45f, runSpeedDp = 260f, flies = false,
            jumpDxDp = 200f, jumpUpDp = 260f, jumpDownDp = 500f, crouchTime = 0.3f,
            wJump = .15f, wWalk = .17f, wRun = .14f, wKnock = 0f, wSleep = .13f, wSit = .09f,
            sleepMin = 8f, sleepMax = 16f,
            specials = listOf(
                Special("juggle a pebble", .12f, 4f, 7f),
                Special("groom face", .10f, 3f, 5f),
                Special("crack a shell", .10f, 4f, 7f, sleepAfter = .3f),
            ),
            topExtentDp = 56f, sideExtentDp = 47f,   // measured: juggled pebble; belly-slide speed lines
        )
        val OWL = Species(
            "owl", "Owl", halfWidthDp = 16f, walkSpeedDp = 30f, runSpeedDp = 0f, flies = true,
            jumpDxDp = 700f, jumpUpDp = 1400f, jumpDownDp = 1800f, crouchTime = 0.2f,
            fallGravityScale = .35f, maxFallSpeedDp = 260f,
            wJump = .25f, wWalk = .10f, wRun = .05f, wKnock = 0f, wSleep = .16f, wSit = .12f,
            sleepMin = 8f, sleepMax = 16f,
            specials = listOf(
                Special("hoot", .10f, 2.5f, 4f),
                Special("head tilt", .14f, 3f, 5f),
                Special("wing stretch", .08f, 2.5f, 4f),
            ),
            topExtentDp = 54f, sideExtentDp = 34f,   // measured: "hoo"; wings out when crouching
        )
        val PARROT = Species(
            "parrot", "Parrot", halfWidthDp = 15f, walkSpeedDp = 40f, runSpeedDp = 0f, flies = true,
            jumpDxDp = 600f, jumpUpDp = 1400f, jumpDownDp = 1800f, crouchTime = 0.15f,
            fallGravityScale = .35f, maxFallSpeedDp = 280f,
            wJump = .25f, wWalk = .12f, wRun = .06f, wKnock = .07f, wSleep = .08f, wSit = .07f,
            sleepMin = 6f, sleepMax = 12f,
            specials = listOf(
                Special("dance", .10f, 4f, 7f),
                Special("talk", .10f, 3f, 4.5f),
                Special("hang upside down", .08f, 4f, 8f),
                Special("preen", .07f, 3f, 5f),
            ),
            knockProps = listOf(PROP_CRACKER, PROP_MUG),
            topExtentDp = 56f, sideExtentDp = 22f,   // measured: dance notes; dance sway (speech bubble excluded)
        )

        val ALL = listOf(CAT, DOG, OTTER, OWL, PARROT)
        fun byId(id: String?) = ALL.firstOrNull { it.id == id } ?: CAT

        const val PROP_MUG = 0
        const val PROP_PLANT = 1
        const val PROP_YARN = 2
        const val PROP_BALL = 3
        const val PROP_BONE = 4
        const val PROP_CRACKER = 5
        const val PROP_MOUSE = 6
    }
}
