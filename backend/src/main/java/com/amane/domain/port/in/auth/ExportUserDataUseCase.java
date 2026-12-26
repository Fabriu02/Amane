package com.amane.domain.port.in.auth;

import com.amane.domain.model.UserDataExport;
import java.util.UUID;

/**
 * Exports all personal user data in a portable structure (F-AUTH-006, RN-023, ADR-002).
 */
public interface ExportUserDataUseCase {

    UserDataExport exportUserData(UUID userId);
}
