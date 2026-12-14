package com.taskflow.config;

import com.taskflow.project.Project;
import com.taskflow.project.ProjectRepository;
import com.taskflow.task.Task;
import com.taskflow.task.TaskPriority;
import com.taskflow.task.TaskRepository;
import com.taskflow.task.TaskStatus;
import com.taskflow.user.Role;
import com.taskflow.user.User;
import com.taskflow.user.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

/**
 * Seeds demo accounts and a sample project the first time the app starts.
 * Disabled in tests and production through {@code app.seed.enabled}.
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.seed.enabled", havingValue = "true")
public class DataInitializer implements CommandLineRunner {

    private final UserRepository userRepository;
    private final ProjectRepository projectRepository;
    private final TaskRepository taskRepository;
    private final PasswordEncoder passwordEncoder;

    @Override
    @Transactional
    public void run(String... args) {
        if (userRepository.count() > 0) {
            log.info("Database already contains data - skipping demo seed");
            return;
        }

        User admin = createUser("Admin User", "admin@taskflow.dev", "Admin@123", Role.ADMIN);
        User demo = createUser("Demo User", "demo@taskflow.dev", "Demo@123", Role.USER);
        User priya = createUser("Priya Sharma", "priya@taskflow.dev", "Priya@123", Role.USER);

        Project project = Project.builder()
                .name("TaskFlow Website")
                .description("Marketing website and customer dashboard for the TaskFlow product.")
                .owner(demo)
                .members(new java.util.HashSet<>(java.util.Set.of(priya)))
                .build();
        project = projectRepository.save(project);

        taskRepository.saveAll(List.of(
                Task.builder()
                        .title("Design the landing page")
                        .description("Hero, feature grid, pricing table and footer.")
                        .status(TaskStatus.IN_PROGRESS)
                        .priority(TaskPriority.HIGH)
                        .dueDate(LocalDate.now().plusDays(5))
                        .project(project)
                        .assignee(priya)
                        .build(),
                Task.builder()
                        .title("Set up CI pipeline")
                        .description("Build, test and publish a Docker image on every push.")
                        .status(TaskStatus.TODO)
                        .priority(TaskPriority.MEDIUM)
                        .dueDate(LocalDate.now().plusDays(10))
                        .project(project)
                        .assignee(demo)
                        .build(),
                Task.builder()
                        .title("Write API documentation")
                        .status(TaskStatus.DONE)
                        .priority(TaskPriority.LOW)
                        .dueDate(LocalDate.now().minusDays(2))
                        .project(project)
                        .assignee(demo)
                        .build()
        ));

        log.info("""

                ==========================================================
                 Demo data created
                 ----------------------------------------------------------
                 Admin : admin@taskflow.dev / Admin@123
                 User  : demo@taskflow.dev  / Demo@123
                 User  : priya@taskflow.dev / Priya@123
                ==========================================================
                """);
    }

    private User createUser(String fullName, String email, String rawPassword, Role role) {
        return userRepository.save(User.builder()
                .fullName(fullName)
                .email(email)
                .password(passwordEncoder.encode(rawPassword))
                .role(role)
                .build());
    }
}
