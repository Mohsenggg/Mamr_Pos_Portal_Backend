package com.mamr.management_portal_backend.branch.presentation.dto.request;

import com.mamr.management_portal_backend.branch.persistence.model.BranchStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class UpdateBranchRequest {

    @NotBlank(message = "Branch name is required")
    @Size(max = 255, message = "Branch name must be at most 255 characters")
    private String name;

    @Size(max = 500, message = "Branch address must be at most 500 characters")
    private String address;

    @Size(max = 50, message = "Branch phone must be at most 50 characters")
    private String phone;

    private BranchStatus status;
}
