package com.bankati.issuer.service;

import java.time.Clock;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.bankati.issuer.domain.Holder;
import com.bankati.issuer.domain.Role;
import com.bankati.issuer.dto.HolderRequest;
import com.bankati.issuer.dto.HolderResponse;
import com.bankati.issuer.dto.UserInfo;
import com.bankati.issuer.exception.Errors;
import com.bankati.issuer.repository.HolderRepository;
import com.bankati.issuer.security.AuthenticatedUser;

@Service
public class HolderService {

    private final HolderRepository holders;
    private final AccessService access;
    private final UserDirectory directory;
    private final Clock clock;

    public HolderService(HolderRepository holders, AccessService access, UserDirectory directory, Clock clock) {
        this.holders = holders;
        this.access = access;
        this.directory = directory;
        this.clock = clock;
    }

    /** Crée un porteur pour un utilisateur CLIENT existant et actif du socle. */
    @Transactional
    public HolderResponse create(AuthenticatedUser user, HolderRequest request) {
        access.requireStaff(user);
        if (holders.findByUserId(request.userId()).isPresent()) {
            throw Errors.conflict("HOLDER_ALREADY_EXISTS", "Cet utilisateur est déjà porteur");
        }
        UserInfo info = directory.find(request.userId())
                .orElseThrow(() -> Errors.unprocessable("USER_NOT_ELIGIBLE", "Utilisateur introuvable"));
        if (info.role() != Role.CLIENT || !info.isActive()) {
            throw Errors.unprocessable("USER_NOT_ELIGIBLE", "L'utilisateur doit être un CLIENT actif");
        }
        Holder holder = holders.save(new Holder(request.userId(), request.fullName(), clock.instant()));
        return HolderResponse.from(holder);
    }

    @Transactional(readOnly = true)
    public HolderResponse me(AuthenticatedUser user) {
        return HolderResponse.from(access.holderOfUser(user));
    }

    @Transactional(readOnly = true)
    public HolderResponse get(AuthenticatedUser user, UUID holderId) {
        return HolderResponse.from(access.holder(holderId, user));
    }
}
