package com.tourneykit.security.rbac;

import com.tourneykit.common.exception.AppException;
import com.tourneykit.common.exception.ErrorCode;
import com.tourneykit.modules.auth.entity.TournamentRoleAssignment.RoleType;
import com.tourneykit.modules.auth.entity.User;
import com.tourneykit.modules.auth.repository.TournamentRoleRepository;
import com.tourneykit.modules.auth.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class TournamentAccessGuard {

    private final UserRepository userRepository;
    private final TournamentRoleRepository tournamentRoleRepository;

    public User requireUser(String email) {
        if (email == null || email.isBlank()) {
            throw new AppException(ErrorCode.UNAUTHORIZED);
        }
        return userRepository.findByEmailIgnoreCase(email)
                .orElseThrow(() -> new AppException(ErrorCode.UNAUTHORIZED, "Tài khoản không tồn tại"));
    }

    public User requireOrganizer(Long tournamentId, String email) {
        User user = requireUser(email);
        boolean isOrganizer = tournamentRoleRepository.existsByTournamentIdAndUserIdAndRole(
                tournamentId, user.getId(), RoleType.ORGANIZER);
        if (!isOrganizer) {
            throw new AppException(ErrorCode.FORBIDDEN, "Chỉ Ban tổ chức của giải mới có quyền thực hiện thao tác này");
        }
        return user;
    }

    public User requireOrganizerOrAdmin(Long tournamentId, String email) {
        User user = requireUser(email);
        if ("ADMIN".equalsIgnoreCase(user.getSystemRole())) {
            return user;
        }
        boolean isOrganizer = tournamentRoleRepository.existsByTournamentIdAndUserIdAndRole(
                tournamentId, user.getId(), RoleType.ORGANIZER);
        if (!isOrganizer) {
            throw new AppException(ErrorCode.FORBIDDEN,
                    "Chỉ Ban tổ chức của giải hoặc Quản trị viên mới có quyền thực hiện thao tác này");
        }
        return user;
    }
}
