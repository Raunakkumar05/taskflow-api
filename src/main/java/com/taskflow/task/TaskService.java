package com.taskflow.task;

import com.taskflow.common.PageResponse;
import com.taskflow.common.exception.ApiException;
import com.taskflow.common.exception.ConflictException;
import com.taskflow.common.exception.ForbiddenException;
import com.taskflow.common.exception.ResourceNotFoundException;
import com.taskflow.project.Project;
import com.taskflow.project.ProjectAccess;
import com.taskflow.project.ProjectRepository;
import com.taskflow.task.dto.TaskRequest;
import com.taskflow.task.dto.TaskResponse;
import com.taskflow.task.dto.TaskStatsResponse;
import com.taskflow.task.dto.TaskUpdateRequest;
import com.taskflow.user.User;
import com.taskflow.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class TaskService {

    private final TaskRepository taskRepository;
    private final ProjectRepository projectRepository;
    private final UserRepository userRepository;
    private final ProjectAccess projectAccess;

    @Transactional
    public TaskResponse create(Long projectId, TaskRequest request, User currentUser) {
        Project project = findProject(projectId);
        projectAccess.requireRead(project, currentUser);

        Task task = Task.builder()
                .title(request.title().trim())
                .description(request.description())
                .status(request.status() == null ? TaskStatus.TODO : request.status())
                .priority(request.priority() == null ? TaskPriority.MEDIUM : request.priority())
                .dueDate(request.dueDate())
                .project(project)
                .assignee(resolveAssignee(project, request.assigneeId()))
                .build();

        return TaskResponse.from(taskRepository.save(task));
    }

    public PageResponse<TaskResponse> listByProject(Long projectId,
                                                    TaskStatus status,
                                                    TaskPriority priority,
                                                    Long assigneeId,
                                                    String search,
                                                    Pageable pageable,
                                                    User currentUser) {
        Project project = findProject(projectId);
        projectAccess.requireRead(project, currentUser);

        var specification = TaskSpecifications.combine(projectId, status, priority, assigneeId, search);
        return PageResponse.from(taskRepository.findAll(specification, pageable), TaskResponse::from);
    }

    /** Tasks assigned to the current user, across all projects. */
    public PageResponse<TaskResponse> myTasks(TaskStatus status, Pageable pageable, User currentUser) {
        var specification = TaskSpecifications.combine(null, status, null, currentUser.getId(), null);
        return PageResponse.from(taskRepository.findAll(specification, pageable), TaskResponse::from);
    }

    public TaskResponse get(Long taskId, User currentUser) {
        Task task = findTask(taskId);
        projectAccess.requireRead(task.getProject(), currentUser);
        return TaskResponse.from(task);
    }

    @Transactional
    public TaskResponse update(Long taskId, TaskUpdateRequest request, User currentUser) {
        Task task = findTask(taskId);
        projectAccess.requireRead(task.getProject(), currentUser);

        if (request.title() != null) {
            if (request.title().isBlank()) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "title must not be blank");
            }
            task.setTitle(request.title().trim());
        }
        if (request.description() != null) {
            task.setDescription(request.description());
        }
        if (request.status() != null) {
            task.setStatus(request.status());
        }
        if (request.priority() != null) {
            task.setPriority(request.priority());
        }
        if (request.dueDate() != null) {
            task.setDueDate(request.dueDate());
        }
        if (Boolean.TRUE.equals(request.clearAssignee())) {
            task.setAssignee(null);
        } else if (request.assigneeId() != null) {
            task.setAssignee(resolveAssignee(task.getProject(), request.assigneeId()));
        }

        return TaskResponse.from(taskRepository.save(task));
    }

    @Transactional
    public void delete(Long taskId, User currentUser) {
        Task task = findTask(taskId);
        Project project = task.getProject();

        boolean isAssignee = task.getAssignee() != null
                && task.getAssignee().getId().equals(currentUser.getId());

        if (!projectAccess.canManage(project, currentUser) && !isAssignee) {
            throw new ForbiddenException("Only the project owner or the assignee can delete this task");
        }

        taskRepository.delete(task);
    }

    public TaskStatsResponse stats(Long projectId, User currentUser) {
        Project project = findProject(projectId);
        projectAccess.requireRead(project, currentUser);

        long todo = taskRepository.countByProjectIdAndStatus(projectId, TaskStatus.TODO);
        long inProgress = taskRepository.countByProjectIdAndStatus(projectId, TaskStatus.IN_PROGRESS);
        long inReview = taskRepository.countByProjectIdAndStatus(projectId, TaskStatus.IN_REVIEW);
        long done = taskRepository.countByProjectIdAndStatus(projectId, TaskStatus.DONE);

        long overdue = taskRepository.findAll(TaskSpecifications.combine(projectId, null, null, null, null))
                .stream()
                .filter(task -> task.getDueDate() != null
                        && task.getDueDate().isBefore(LocalDate.now())
                        && task.getStatus() != TaskStatus.DONE)
                .count();

        return new TaskStatsResponse(todo + inProgress + inReview + done, todo, inProgress, inReview, done, overdue);
    }

    private Project findProject(Long projectId) {
        return projectRepository.findById(projectId)
                .orElseThrow(() -> new ResourceNotFoundException("Project", projectId));
    }

    private Task findTask(Long taskId) {
        return taskRepository.findById(taskId)
                .orElseThrow(() -> new ResourceNotFoundException("Task", taskId));
    }

    /**
     * A task can only be assigned to the project owner or one of its members.
     */
    private User resolveAssignee(Project project, Long assigneeId) {
        if (assigneeId == null) {
            return null;
        }

        User assignee = userRepository.findById(assigneeId)
                .orElseThrow(() -> new ResourceNotFoundException("User", assigneeId));

        boolean isOwner = project.getOwner().getId().equals(assigneeId);
        if (!isOwner && !projectAccess.isMember(project, assignee)) {
            throw new ConflictException("Assignee must be a member of the project");
        }

        return assignee;
    }
}
