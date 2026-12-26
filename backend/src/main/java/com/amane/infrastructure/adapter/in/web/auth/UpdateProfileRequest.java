package com.amane.infrastructure.adapter.in.web.auth;

import com.amane.domain.model.Visibility;
import jakarta.validation.constraints.Size;

/**
 * Matches OpenAPI schema UpdateProfileRequest (F-TRK-006, RN-024..025).
 * Distinguishes omitted bio from explicitly provided null bio for PATCH semantics.
 */
public class UpdateProfileRequest {

    private boolean bioProvided;

    @Size(max = 250, message = "Bio must not exceed 250 characters")
    private String bio;

    private Visibility listVisibility;
    private Visibility notesVisibility;

    public boolean isBioProvided() {
        return bioProvided;
    }

    public String getBio() {
        return bio;
    }

    public void setBio(String bio) {
        this.bioProvided = true;
        this.bio = bio;
    }

    public Visibility getListVisibility() {
        return listVisibility;
    }

    public void setListVisibility(Visibility listVisibility) {
        this.listVisibility = listVisibility;
    }

    public Visibility getNotesVisibility() {
        return notesVisibility;
    }

    public void setNotesVisibility(Visibility notesVisibility) {
        this.notesVisibility = notesVisibility;
    }
}
