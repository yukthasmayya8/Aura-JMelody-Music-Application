package aura;

/**
 * Fat-jar entry point. This class deliberately does NOT extend javafx.application.Application:
 * when an Application subclass is the jar entry point on the classpath, the JavaFX
 * launcher aborts with "JavaFX runtime components are missing". Delegating via a
 * plain main() (verified at runtime) avoids that. `mvn javafx:run` still uses
 * AuraPlayerApp directly via the module path.
 */
public final class Launcher {
    private Launcher() {}
    public static void main(String[] args) {
        AuraPlayerApp.main(args);
    }
}
