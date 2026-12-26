package com.amane.domain.port.in.auth;

import com.amane.domain.model.User;
import com.amane.domain.model.Visibility;
import java.util.UUID;

/**
 * Updates profile biography and privacy visibility settings (F-TRK-006, RN-024..025).
 */
public interface UpdatePrivacySettingsUseCase {

    User updateProfileAndPrivacy(UUID userId, UpdateProfileCommand command);

    record UpdateProfileCommand(
            boolean updateBio,
            String bio,
            Visibility listVisibility,
            Visibility notesVisibility
    ) {
    }
}
