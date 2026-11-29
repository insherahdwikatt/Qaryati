package com.qaryati.starter;

import com.qaryati.QaryatiApplication;
import org.springframework.boot.SpringApplication;
import com.qaryati.user.PasswordInput;

/** Explicit one-shot entry point, never an ApplicationRunner or an HTTP endpoint. */
public final class StarterDataCommand {
    private StarterDataCommand() {}
    public static void main(String[] args) {
        int code = 0;
        try {
            requireLocalInvocation(System.getenv("QARYATI_STARTER_ENABLED"), System.getenv("SPRING_PROFILES_ACTIVE"),
                    System.getenv("QARYATI_STARTER_USERNAME"), System.getenv("QARYATI_STARTER_PASSWORD"));
            // No caller-supplied arguments: secrets remain environment-only; port zero avoids the normal app.
            if (args.length != 0) throw new StarterImportException("Starter command takes no arguments; use the documented local environment variables.");
            var app = new SpringApplication(QaryatiApplication.class);
            app.setLogStartupInfo(false);
            try (var context = app.run("--spring.profiles.active=dev", "--server.port=0",
                    "--QARYATI_PROVISION_ENABLED=false", "--qaryati.seed.enabled=false", "--qaryati.geocoding.enabled=false")) {
                var result = context.getBean(StarterImportCommand.class).execute(System.getenv("QARYATI_STARTER_USERNAME"), System.getenv("QARYATI_STARTER_PASSWORD"));
                System.out.println(result.alreadyImported() ? "Starter dataset already imported; existing edits and review history retained." : "Starter dataset imported atomically. NEW reviewable claims are PENDING; adopted records keep their review state.");
                result.ids().forEach((key, id) -> System.out.println(key + " = " + id));
                result.notices().forEach(System.out::println);
            }
        } catch (StarterImportException safe) { System.err.println(safe.getMessage()); code = 1; }
        catch (RuntimeException failure) { System.err.println("Starter import failed. No partial dataset was committed. Check local startup/database availability; do not reset data."); code = 1; }
        System.exit(code);
    }
    static void requireLocalInvocation(String enabled, String profiles, String username, String password) {
        if (!"true".equals(enabled) || (profiles != null && !profiles.isBlank() && !"dev".equals(profiles)))
            throw new StarterImportException("Starter import is disabled by default and allowed only for explicit local dev invocation.");
        if (username == null || username.isBlank() || password == null || password.isEmpty())
            throw new StarterImportException("Set QARYATI_STARTER_USERNAME and QARYATI_STARTER_PASSWORD before starting the importer.");
        if (!PasswordInput.isSupported(password)) throw new StarterImportException("Starter password must satisfy the existing 1..72 UTF-8-byte login rule.");
    }
}
