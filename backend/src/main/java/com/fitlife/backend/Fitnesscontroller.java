package com.fitlife.backend;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import jakarta.servlet.http.HttpSession;
@RestController
@RequestMapping("/api")
public class Fitnesscontroller {

    private final JdbcTemplate jdbc;

    public Fitnesscontroller(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    private int userId(HttpSession session) {
        Object id = session.getAttribute("userId");
        if (id == null) {
            throw new IllegalStateException("Please login first");
        }
        return (Integer) id;
    }

    // =========================
    // DAILY ACTIVITY
    // =========================

    @GetMapping("/activity")
    public List<Map<String, Object>> activity(HttpSession session) {
        return jdbc.queryForList(
            "SELECT * FROM activitylogs WHERE user_id=? " +
            "ORDER BY log_date DESC",
            userId(session)
        );
    }

    @PostMapping("/activity")
    public Map<String, Object> saveActivity(
            @RequestBody Map<String, Object> d,
            HttpSession session) {

        int uid = userId(session);
        String date = String.valueOf(d.get("date"));

        jdbc.update("""
            INSERT INTO activitylogs
            (user_id, log_date, steps, active_minutes,
             water_liters, sleep_hours)
            VALUES (?, ?, ?, ?, ?, ?)
            ON DUPLICATE KEY UPDATE
            steps=VALUES(steps),
            active_minutes=VALUES(active_minutes),
            water_liters=VALUES(water_liters),
            sleep_hours=VALUES(sleep_hours)
            """,
            uid,
            date,
            d.getOrDefault("steps", 0),
            d.getOrDefault("activeMinutes", 0),
            d.getOrDefault("water", 0),
            d.getOrDefault("sleep", 0)
        );

        return Map.of("success", true);
    }

    // =========================
    // WORKOUTS
    // =========================

    @GetMapping("/workouts")
    public List<Map<String, Object>> workouts(HttpSession session) {
        return jdbc.queryForList(
            "SELECT * FROM workouts WHERE user_id=? " +
            "ORDER BY workout_date DESC, workout_id DESC",
            userId(session)
        );
    }

    @PostMapping("/workouts")
    public Map<String, Object> saveWorkout(
            @RequestBody Map<String, Object> d,
            HttpSession session) {

        int uid = userId(session);

        jdbc.update(
            "INSERT INTO workouts " +
            "(user_id, workout_name, workout_date, duration_minutes, notes) " +
            "VALUES (?, ?, ?, ?, ?)",
            uid,
            d.get("name"),
            d.get("date"),
            d.getOrDefault("duration", 0),
            d.getOrDefault("notes", "")
        );

        int workoutId = jdbc.queryForObject(
            "SELECT LAST_INSERT_ID()",
            Integer.class
        );

       List<Map<String, Object>> exercises =
        (List<Map<String, Object>>) d.getOrDefault(
            "exercises", new ArrayList<>());
        for (Map<String, Object> e : exercises) {
            jdbc.update(
                "INSERT INTO workout_exercises " +
                "(workout_id, exercise_name, muscle_group, " +
                "sets_count, reps, weight_kg) " +
                "VALUES (?, ?, ?, ?, ?, ?)",
                workoutId,
                e.get("name"),
                e.getOrDefault("muscle", ""),
                e.getOrDefault("sets", 0),
                e.getOrDefault("reps", 0),
                e.getOrDefault("weight", 0)
            );
        }

        return Map.of(
            "success", true,
            "workoutId", workoutId
        );
    }

    @GetMapping("/workouts/{id}/exercises")
    public List<Map<String, Object>> workoutExercises(
            @PathVariable int id,
            HttpSession session) {

        int uid = userId(session);

        return jdbc.queryForList(
            "SELECT e.* FROM workout_exercises e " +
            "JOIN workouts w ON e.workout_id=w.workout_id " +
            "WHERE w.workout_id=? AND w.user_id=?",
            id, uid
        );
    }

    // =========================
    // NUTRITION / FOOD DIARY
    // =========================

    @GetMapping("/meals")
    public List<Map<String, Object>> meals(
            @RequestParam(required = false) String date,
            HttpSession session) {

        if (date == null || date.isBlank()) {
            return jdbc.queryForList(
                "SELECT * FROM meals WHERE user_id=? " +
                "ORDER BY meal_date DESC, meal_id DESC",
                userId(session)
            );
        }

        return jdbc.queryForList(
            "SELECT * FROM meals WHERE user_id=? AND meal_date=? " +
            "ORDER BY meal_id DESC",
            userId(session), date
        );
    }

    @PostMapping("/meals")
    public Map<String, Object> saveMeal(
            @RequestBody Map<String, Object> d,
            HttpSession session) {

        jdbc.update(
            "INSERT INTO meals " +
            "(user_id, meal_date, meal_type, food_name, " +
            "calories, protein, carbs, fats) " +
            "VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
            userId(session),
            d.get("date"),
            d.getOrDefault("type", "Other"),
            d.get("food"),
            d.getOrDefault("calories", 0),
            d.getOrDefault("protein", 0),
            d.getOrDefault("carbs", 0),
            d.getOrDefault("fats", 0)
        );

        return Map.of("success", true);
    }

    @DeleteMapping("/meals/{id}")
    public Map<String, Object> deleteMeal(
            @PathVariable int id,
            HttpSession session) {

        jdbc.update(
            "DELETE FROM meals WHERE meal_id=? AND user_id=?",
            id, userId(session)
        );

        return Map.of("success", true);
    }

    // =========================
    // WEIGHT / BODY MEASUREMENTS
    // =========================

    @GetMapping("/measurements")
    public List<Map<String, Object>> measurements(
            HttpSession session) {

        return jdbc.queryForList(
            "SELECT * FROM bodymeasurements WHERE user_id=? " +
            "ORDER BY measurement_date DESC",
            userId(session)
        );
    }

    @PostMapping("/measurements")
    public Map<String, Object> saveMeasurement(
            @RequestBody Map<String, Object> d,
            HttpSession session) {

        jdbc.update(
            "INSERT INTO bodymeasurements " +
            "(user_id, measurement_date, weight_kg, waist_cm, " +
            "chest_cm, hips_cm, bodyfat_percent, notes) " +
            "VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
            userId(session),
            d.get("date"),
            d.get("weight"),
            d.get("waist"),
            d.get("chest"),
            d.get("hips"),
            d.get("bodyFat"),
            d.getOrDefault("notes", "")
        );

        return Map.of("success", true);
    }

    // =========================
    // DASHBOARD SUMMARY
    // =========================

    @GetMapping("/dashboard")
    public Map<String, Object> dashboard(HttpSession session) {

        int uid = userId(session);

        Map<String, Object> user = jdbc.queryForMap(
            "SELECT user_id, full_name, email, age, height_cm, weight_kg " +
            "FROM users WHERE user_id=?",
            uid
        );

        List<Map<String, Object>> todayActivity =
            jdbc.queryForList(
                "SELECT * FROM activitylogs " +
                "WHERE user_id=? AND log_date=CURDATE()",
                uid
            );

        List<Map<String, Object>> todayMeals =
            jdbc.queryForList(
                "SELECT * FROM meals WHERE user_id=? " +
                "AND meal_date=CURDATE()",
                uid
            );

        List<Map<String, Object>> recentWorkouts =
            jdbc.queryForList(
                "SELECT * FROM workouts WHERE user_id=? " +
                "ORDER BY workout_date DESC LIMIT 5",
                uid
            );

        return Map.of(
            "user", user,
            "activity", todayActivity,
            "meals", todayMeals,
            "workouts", recentWorkouts
        );
    }
}

    

