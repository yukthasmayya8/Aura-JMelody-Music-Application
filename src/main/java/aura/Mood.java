public class Mood {
    public static void showMoods() {
        String[] moods = {
            "Happy", "Sad", "Relaxed",
            "Excited", "Adventurous", "Motivational"
        };

        System.out.println("\nChoose Your Mood:");
        for (String mood : moods) {
            System.out.println("- " + mood);
        }
    }
}
