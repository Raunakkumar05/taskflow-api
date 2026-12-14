package com.taskflow.project;

import com.taskflow.common.exception.ForbiddenException;
import com.taskflow.user.Role;
import com.taskflow.user.User;
import org.springframework.stereotype.Component;

/**
 * Single place that answers "is this user allowed to touch this project?".
 * Keeping the rules here avoids duplicating them in every service method.
 */
@Component
public class ProjectAccess {

    public boolean isAdmin(User user) {
        return user.getRole() == Role.ADMIN;
    }

    public boolean isOwner(Project project, User user) {
        return project.getOwner().getId().equals(user.getId());
    }

    public boolean isMember(Project project, User user) {
        return project.getMembers().stream()
                .anyMatch(member -> member.getId().equals(user.getId()));
    }

    /** Owner, member or admin - may read the project and its tasks. */
    public boolean canRead(Project project, User user) {
        return isAdmin(user) || isOwner(project, user) || isMember(project, user);
    }

    /** Owner or admin - may edit/delete the project and manage members. */
    public boolean canManage(Project project, User user) {
        return isAdmin(user) || isOwner(project, user);
    }

    public void requireRead(Project project, User user) {
        if (!canRead(project, user)) {
            throw new ForbiddenException("You do not have access to this project");
        }
    }

    public void requireManage(Project project, User user) {
        if (!canManage(project, user)) {
            throw new ForbiddenException("Only the project owner can perform this action");
        }
    }
}
