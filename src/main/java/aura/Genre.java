public class Genre {
    public static void showGenres() {
        String[] genres = {
            "Romance", "Comedy", "Horror",
            "Thriller", "Action", "Drama",
            "Adventure", "Fantasy"
        };

        System.out.println("\nAvailable Genres:");
        for (String genre : genres) {
            System.out.println("- " + genre);
        }
    }
}
