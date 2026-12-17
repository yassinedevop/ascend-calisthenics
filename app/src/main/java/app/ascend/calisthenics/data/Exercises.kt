package app.ascend.calisthenics.data

import app.ascend.calisthenics.data.Category.CARDIO
import app.ascend.calisthenics.data.Category.CORE
import app.ascend.calisthenics.data.Category.LEGS
import app.ascend.calisthenics.data.Category.PUSH
import app.ascend.calisthenics.data.Measure.REPS
import app.ascend.calisthenics.data.Measure.SECONDS

/**
 * Bodyweight-only library, designed for training at home with no equipment.
 * Harder progressions unlock as the player levels up.
 */
object Exercises {
    val all: List<Exercise> = listOf(
        // ---- PUSH (chest, shoulders, triceps) ----
        Exercise("wall_pushup", "Wall Push-up", PUSH, Stat.STR, REPS, 1, 15, 1,
            "Hands on a wall at shoulder height, body straight, lower chest to the wall."),
        Exercise("knee_pushup", "Knee Push-up", PUSH, Stat.STR, REPS, 1, 10, 1,
            "Knees on the floor, hips in line with shoulders, chest to the floor."),
        Exercise("pushup", "Push-up", PUSH, Stat.STR, REPS, 2, 10, 3,
            "Body in a rigid plank, elbows ~45°, chest touches the floor every rep."),
        Exercise("wide_pushup", "Wide Push-up", PUSH, Stat.STR, REPS, 2, 10, 5,
            "Hands wider than shoulders, full range of motion."),
        Exercise("diamond_pushup", "Diamond Push-up", PUSH, Stat.STR, REPS, 3, 8, 8,
            "Index fingers and thumbs touching under the chest, elbows tight."),
        Exercise("pike_pushup", "Pike Push-up", PUSH, Stat.STR, REPS, 3, 8, 11,
            "Hips high in an inverted V, lower the head toward the floor in front of hands."),
        Exercise("hindu_pushup", "Hindu Push-up", PUSH, Stat.STR, REPS, 3, 8, 14,
            "Start in downward dog, swoop the chest low and up into a cobra, reverse."),
        Exercise("archer_pushup", "Archer Push-up", PUSH, Stat.STR, REPS, 4, 6, 20,
            "Very wide hands, shift onto one arm while the other stays straight. Count each side."),
        Exercise("pseudo_planche_pushup", "Pseudo-Planche Push-up", PUSH, Stat.STR, REPS, 5, 6, 28,
            "Hands by the hips, fingers turned out, lean forward over the hands."),
        Exercise("clap_pushup", "Clap Push-up", PUSH, Stat.AGI, REPS, 5, 5, 34,
            "Explode up so the hands leave the floor, clap, land soft."),

        // ---- LEGS & glutes ----
        Exercise("squat", "Air Squat", LEGS, Stat.END, REPS, 1, 15, 1,
            "Feet shoulder-width, sit back and down until thighs are parallel, chest up."),
        Exercise("glute_bridge", "Glute Bridge", LEGS, Stat.END, REPS, 1, 15, 1,
            "Lie on your back, knees bent, drive hips up and squeeze glutes at the top."),
        Exercise("calf_raise", "Calf Raise", LEGS, Stat.END, REPS, 1, 20, 1,
            "Rise onto the balls of your feet, pause, lower slowly."),
        Exercise("reverse_lunge", "Reverse Lunge", LEGS, Stat.END, REPS, 2, 16, 2,
            "Step back, back knee almost to the floor, front shin vertical. Count both legs."),
        Exercise("wall_sit", "Wall Sit", LEGS, Stat.END, SECONDS, 2, 30, 4,
            "Back flat on the wall, thighs parallel to the floor, hold."),
        Exercise("jump_squat", "Jump Squat", LEGS, Stat.AGI, REPS, 3, 10, 7,
            "Squat down, then jump as high as possible. Land soft and go straight into the next rep."),
        Exercise("single_leg_bridge", "Single-Leg Glute Bridge", LEGS, Stat.END, REPS, 3, 10, 10,
            "One foot planted, other leg extended, drive the hips up. Count both legs."),
        Exercise("cossack_squat", "Cossack Squat", LEGS, Stat.END, REPS, 3, 10, 13,
            "Wide stance, shift down onto one leg while the other stays straight. Count both sides."),
        Exercise("jump_lunge", "Jumping Lunge", LEGS, Stat.AGI, REPS, 4, 12, 17,
            "From a lunge, jump and switch legs in the air."),
        Exercise("shrimp_squat", "Shrimp Squat (assisted)", LEGS, Stat.END, REPS, 4, 6, 23,
            "Hold one foot behind you, lower until the back knee touches the floor. Touch the wall for balance."),
        Exercise("pistol_squat", "Pistol Squat", LEGS, Stat.END, REPS, 5, 5, 30,
            "Single-leg squat to full depth, other leg straight in front. Count each leg."),

        // ---- CORE & back ----
        Exercise("crunch", "Crunch", CORE, Stat.CORE, REPS, 1, 15, 1,
            "Lower back on the floor, curl the shoulders up, exhale at the top."),
        Exercise("plank", "Plank", CORE, Stat.CORE, SECONDS, 1, 30, 1,
            "Forearms down, body straight from head to heels, squeeze glutes and abs."),
        Exercise("superman", "Superman Hold", CORE, Stat.CORE, SECONDS, 1, 20, 1,
            "Face down, lift arms, chest and legs off the floor and hold."),
        Exercise("situp", "Sit-up", CORE, Stat.CORE, REPS, 2, 12, 2,
            "Feet planted, roll up to sitting, lower with control."),
        Exercise("leg_raise", "Lying Leg Raise", CORE, Stat.CORE, REPS, 2, 10, 4,
            "Lower back pressed to the floor, raise straight legs to vertical, lower slowly."),
        Exercise("bicycle_crunch", "Bicycle Crunch", CORE, Stat.CORE, REPS, 2, 20, 5,
            "Elbow toward the opposite knee, alternate. Count both sides."),
        Exercise("side_plank", "Side Plank", CORE, Stat.CORE, SECONDS, 3, 20, 6,
            "Forearm under the shoulder, hips high. Time is per side, so do both."),
        Exercise("reverse_snow_angel", "Reverse Snow Angel", CORE, Stat.CORE, REPS, 2, 10, 8,
            "Face down, arms hovering, sweep them from the hips to overhead and back."),
        Exercise("hollow_hold", "Hollow Body Hold", CORE, Stat.CORE, SECONDS, 3, 20, 9,
            "Lower back glued to the floor, arms and legs extended and hovering."),
        Exercise("v_up", "V-up", CORE, Stat.CORE, REPS, 4, 10, 15,
            "Lift legs and torso at the same time, touch your toes, lower slowly."),
        Exercise("plank_to_pushup", "Plank to Push-up", CORE, Stat.STR, REPS, 3, 10, 12,
            "From a forearm plank, press up one arm at a time to a high plank and back down."),
        Exercise("dragon_hold", "Lying Straight-Leg Hold", CORE, Stat.CORE, SECONDS, 4, 30, 21,
            "Legs straight, 15 cm off the floor, arms by your sides. Don't let the lower back arch."),

        // ---- CARDIO / conditioning ----
        Exercise("jumping_jack", "Jumping Jacks", CARDIO, Stat.AGI, REPS, 1, 30, 1,
            "Full arm swing overhead, light on the feet."),
        Exercise("high_knees", "High Knees", CARDIO, Stat.AGI, SECONDS, 1, 30, 1,
            "Run in place, knees to hip height, pump the arms."),
        Exercise("mountain_climber", "Mountain Climbers", CARDIO, Stat.AGI, REPS, 2, 20, 2,
            "High plank, drive knees to the chest alternately. Count both legs."),
        Exercise("burpee", "Burpee", CARDIO, Stat.AGI, REPS, 3, 8, 4,
            "Squat, kick back to a plank, chest to the floor, jump up with hands overhead."),
        Exercise("skater", "Skater Jumps", CARDIO, Stat.AGI, REPS, 3, 16, 6,
            "Leap sideways onto one foot, swing the arms, switch. Count both sides."),
        Exercise("plank_jack", "Plank Jacks", CARDIO, Stat.AGI, REPS, 3, 20, 9,
            "In a high plank, jump the feet wide and back together."),
        Exercise("star_jump", "Star Jumps", CARDIO, Stat.AGI, REPS, 4, 10, 16,
            "Explode from a squat into a star shape in the air."),
        Exercise("burpee_tuck", "Burpee + Tuck Jump", CARDIO, Stat.AGI, REPS, 5, 6, 25,
            "Burpee with a knees-to-chest jump at the top."),
    )

    private val byId = all.associateBy { it.id }

    fun get(id: String): Exercise = byId[id] ?: all.first()

    fun unlocked(level: Int, category: Category? = null): List<Exercise> =
        all.filter { it.unlockLevel <= level && (category == null || it.category == category) }

    fun unlockedAt(level: Int): List<Exercise> = all.filter { it.unlockLevel == level }
}
