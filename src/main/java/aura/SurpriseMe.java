import java.util.Random;

public class SurpriseMe {
    public static void surprise() {
        String[] recommendations = {
            "Romantic Movie",
            "Comedy Movie",
            "Thriller Movie",
            "Adventure Movie",
            "Fantasy Movie",
            "Motivational Movie"
        };

        Random random = new Random();
        int index = random.nextInt(recommendations.length);

        System.out.println("\nYour Surprise Recommendation:");
        System.out.println(recommendations[index]);
    }
}
