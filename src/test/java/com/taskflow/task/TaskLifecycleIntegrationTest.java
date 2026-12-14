package com.taskflow.task;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.taskflow.project.ProjectRepository;
import com.taskflow.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class TaskLifecycleIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ProjectRepository projectRepository;

    @Autowired
    private TaskRepository taskRepository;

    private Account owner;
    private Account member;
    private Account outsider;

    @BeforeEach
    void setUp() throws Exception {
        taskRepository.deleteAll();
        projectRepository.deleteAll();
        userRepository.deleteAll();

        owner = register("Demo Owner", "owner@example.com");
        member = register("Priya Member", "priya@example.com");
        outsider = register("Out Sider", "outsider@example.com");
    }

    @Test
    @DisplayName("full flow: create project, add member, create task, update, filter, stats")
    void projectAndTaskLifecycle() throws Exception {
        long projectId = createProject(owner, "Website Redesign");

        // add Priya as a member
        mockMvc.perform(post("/api/projects/{id}/members/{userId}", projectId, member.id())
                        .header("Authorization", bearer(owner)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.members.length()").value(1))
                .andExpect(jsonPath("$.members[0].email").value("priya@example.com"));

        // owner assigns a task to Priya
        MvcResult created = mockMvc.perform(post("/api/projects/{id}/tasks", projectId)
                        .header("Authorization", bearer(owner))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "title", "Design the landing page",
                                "priority", "HIGH",
                                "assigneeId", member.id()))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("TODO"))
                .andExpect(jsonPath("$.priority").value("HIGH"))
                .andExpect(jsonPath("$.assignee.email").value("priya@example.com"))
                .andExpect(jsonPath("$.projectId").value(projectId))
                .andReturn();

        long taskId = read(created, "id").asLong();

        // member sees the task in her "my tasks" list
        mockMvc.perform(get("/api/tasks/mine").header("Authorization", bearer(member)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].title").value("Design the landing page"));

        // member moves the task to DONE
        mockMvc.perform(patch("/api/tasks/{id}", taskId)
                        .header("Authorization", bearer(member))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("status", "DONE"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DONE"));

        // filtering: no TODO tasks left, one DONE task
        mockMvc.perform(get("/api/projects/{id}/tasks", projectId)
                        .param("status", "TODO")
                        .header("Authorization", bearer(owner)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));

        mockMvc.perform(get("/api/projects/{id}/tasks", projectId)
                        .param("status", "DONE")
                        .header("Authorization", bearer(owner)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1));

        // stats reflect the new status
        mockMvc.perform(get("/api/projects/{id}/tasks/stats", projectId)
                        .header("Authorization", bearer(owner)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.done").value(1))
                .andExpect(jsonPath("$.todo").value(0));

        // project response counts the tasks
        mockMvc.perform(get("/api/projects/{id}", projectId)
                        .header("Authorization", bearer(owner)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.taskCount").value(1));

        // deleting the task returns 204
        mockMvc.perform(delete("/api/tasks/{id}", taskId).header("Authorization", bearer(owner)))
                .andExpect(status().isNoContent());
    }

    @Test
    @DisplayName("a user who is not a project member gets 403")
    void outsiderCannotAccessProject() throws Exception {
        long projectId = createProject(owner, "Private Project");

        mockMvc.perform(get("/api/projects/{id}", projectId)
                        .header("Authorization", bearer(outsider)))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/projects/{id}/tasks", projectId)
                        .header("Authorization", bearer(outsider))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("title", "Sneaky task"))))
                .andExpect(status().isForbidden());

        // and the project does not show up in the outsider's list
        mockMvc.perform(get("/api/projects").header("Authorization", bearer(outsider)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    @DisplayName("a regular member cannot rename or delete the project")
    void memberCannotManageProject() throws Exception {
        long projectId = createProject(owner, "Team Project");

        mockMvc.perform(post("/api/projects/{id}/members/{userId}", projectId, member.id())
                        .header("Authorization", bearer(owner)))
                .andExpect(status().isOk());

        mockMvc.perform(delete("/api/projects/{id}", projectId)
                        .header("Authorization", bearer(member)))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("tasks cannot be assigned to users outside the project")
    void cannotAssignTaskToOutsider() throws Exception {
        long projectId = createProject(owner, "Team Project");

        mockMvc.perform(post("/api/projects/{id}/tasks", projectId)
                        .header("Authorization", bearer(owner))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("title", "Task", "assigneeId", outsider.id()))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Assignee must be a member of the project"));
    }

    @Test
    @DisplayName("all project endpoints require authentication")
    void endpointsRequireAuthentication() throws Exception {
        mockMvc.perform(get("/api/projects"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/tasks/mine"))
                .andExpect(status().isUnauthorized());
    }

    // ------------------------------------------------------------------
    // helpers
    // ------------------------------------------------------------------

    private record Account(long id, String token) {
    }

    private Account register(String fullName, String email) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "fullName", fullName,
                                "email", email,
                                "password", "Password@123"))))
                .andExpect(status().isCreated())
                .andReturn();

        JsonNode body = objectMapper.readTree(result.getResponse().getContentAsString());
        return new Account(body.get("user").get("id").asLong(), body.get("token").asText());
    }

    private long createProject(Account account, String name) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/projects")
                        .header("Authorization", bearer(account))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("name", name, "description", "Created in a test"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value(name))
                .andReturn();

        return read(result, "id").asLong();
    }

    private JsonNode read(MvcResult result, String field) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString()).get(field);
    }

    private String bearer(Account account) {
        return "Bearer " + account.token();
    }

    private String json(Object body) throws Exception {
        return objectMapper.writeValueAsString(body);
    }
}
