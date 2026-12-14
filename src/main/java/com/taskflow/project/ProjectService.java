package com.taskflow.project;

import com.taskflow.auth.dto.UserResponse;
import com.taskflow.common.PageResponse;
import com.taskflow.common.exception.ConflictException;
import com.taskflow.common.exception.ResourceNotFoundException;
import com.taskflow.project.dto.ProjectRequest;
import com.taskflow.project.dto.ProjectResponse;
import com.taskflow.user.User;
import com.taskflow.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ProjectService {

    private final ProjectRepository projectRepository;
    private final UserRepository userRepository;
    private final ProjectAccess projectAccess;

    @Transactional
    public ProjectResponse create(ProjectRequest request, User currentUser) {
        Project project = Project.builder()
                .name(request.name().trim())
                .description(request.description())
                .owner(currentUser)
                .build();

        return ProjectResponse.from(projectRepository.save(project));
    }

    public PageResponse<ProjectResponse> list(String search, Pageable pageable, User currentUser) {
        String query = search == null ? "" : search.trim();

        Page<Project> page = projectAccess.isAdmin(currentUser)
                ? projectRepository.findByNameContainingIgnoreCase(query, pageable)
                : projectRepository.findAccessibleByUser(currentUser.getId(), query, pageable);

        return PageResponse.from(page, ProjectResponse::from);
    }

    public ProjectResponse get(Long projectId, User currentUser) {
        Project project = findProject(projectId);
        projectAccess.requireRead(project, currentUser);
        return ProjectResponse.from(project);
    }

    @Transactional
    public ProjectResponse update(Long projectId, ProjectRequest request, User currentUser) {
        Project project = findProject(projectId);
        projectAccess.requireManage(project, currentUser);

        project.setName(request.name().trim());
        project.setDescription(request.description());

        return ProjectResponse.from(projectRepository.save(project));
    }

    @Transactional
    public void delete(Long projectId, User currentUser) {
        Project project = findProject(projectId);
        projectAccess.requireManage(project, currentUser);
        projectRepository.delete(project);
    }

    @Transactional
    public ProjectResponse addMember(Long projectId, Long userId, User currentUser) {
        Project project = findProject(projectId);
        projectAccess.requireManage(project, currentUser);

        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User", userId));

        if (project.getOwner().getId().equals(userId)) {
            throw new ConflictException("The project owner is already part of the project");
        }
        if (projectAccess.isMember(project, user)) {
            throw new ConflictException("User is already a member of this project");
        }

        project.getMembers().add(user);
        return ProjectResponse.from(projectRepository.save(project));
    }

    @Transactional
    public ProjectResponse removeMember(Long projectId, Long userId, User currentUser) {
        Project project = findProject(projectId);
        projectAccess.requireManage(project, currentUser);

        boolean removed = project.getMembers()
                .removeIf(member -> member.getId().equals(userId));

        if (!removed) {
            throw new ResourceNotFoundException("User " + userId + " is not a member of project " + projectId);
        }

        return ProjectResponse.from(projectRepository.save(project));
    }

    public List<UserResponse> listMembers(Long projectId, User currentUser) {
        Project project = findProject(projectId);
        projectAccess.requireRead(project, currentUser);

        return project.getMembers().stream()
                .map(UserResponse::from)
                .toList();
    }

    Project findProject(Long projectId) {
        return projectRepository.findById(projectId)
                .orElseThrow(() -> new ResourceNotFoundException("Project", projectId));
    }
}
