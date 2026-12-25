package com.mamr.management_portal_backend.branch.presentation.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.UUID;

@Data
public class CreateBranchRequest {

    // Optional client-supplied UUID to register an already-operated offline branch without changing its local branch_id
    private UUID id;

    @NotBlank(message = "Branch code is required")
    @Size(max = 30, message = "Branch code must be at most 30 characters")
    private String code;

    @NotBlank(message = "Branch name is required")
    @Size(max = 255, message = "Branch name must be at most 255 characters")
    private String name;

    @Size(max = 500, message = "Branch address must be at most 500 characters")
    private String address;

    @Size(max = 50, message = "Branch phone must be at most 50 characters")
    private String phone;
}
