package com.mamr.management_portal_backend.auth.presentation.dto.response;

import com.mamr.management_portal_backend.auth.persistence.model.Role;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UserDataDto {

    private UUID id;
    private String username;
    private String fullName;
    private Role role;
}
