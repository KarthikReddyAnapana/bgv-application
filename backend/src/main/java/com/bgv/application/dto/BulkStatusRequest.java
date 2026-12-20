package com.bgv.application.dto;

import com.bgv.application.entity.BgvRequest;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

@Data
public class BulkStatusRequest {
    @NotEmpty
    @Size(min = 1, max = 200)
    private List<String> requestIds;

    private BgvRequest.RequestStatus status;

    @NotBlank
    private String comment;

    private String stoppedReason;
}
