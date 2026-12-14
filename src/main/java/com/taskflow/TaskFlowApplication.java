package com.taskflow;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * TaskFlow API - a project & task management REST API.
 *
 * <p>Run with the in-memory H2 database (zero setup):
 * {@code ./mvnw spring-boot:run}</p>
 *
 * <p>Run against MySQL:
 * {@code ./mvnw spring-boot:run -Dspring-boot.run.profiles=mysql}</p>
 */
@SpringBootApplication
public class TaskFlowApplication {

    public static void main(String[] args) {
        SpringApplication.run(TaskFlowApplication.class, args);
    }
}
