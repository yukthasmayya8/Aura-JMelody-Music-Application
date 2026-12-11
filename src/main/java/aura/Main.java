import java.util.Scanner;

public class Main {
    public static void main(String[] args) {
        Scanner sc = new Scanner(System.in);
        int choice;

        do {
            System.out.println("\n===== EXPLORE & PERSONALISATION =====");
            System.out.println("1. Explore Genres");
            System.out.println("2. Explore Moods");
            System.out.println("3. Surprise Me");
            System.out.println("4. Exit");
            System.out.print("Enter your choice: ");

            choice = sc.nextInt();

            switch (choice) {
                case 1:
                    Genre.showGenres();
                    break;
                case 2:
                    Mood.showMoods();
                    break;
                case 3:
                    SurpriseMe.surprise();
                    break;
                case 4:
                    System.out.println("Thank you!");
                    break;
                default:
                    System.out.println("Invalid choice!");
            }
        } while (choice != 4);

        sc.close();
    }
}
