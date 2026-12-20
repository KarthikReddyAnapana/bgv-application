package com.bgv.application.dto;

import com.bgv.application.entity.BgvRequest;
import jakarta.validation.constraints.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import java.time.LocalDate;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class BgvRequestDTO {

    // The request body is validated here; account permissions are checked separately by the service.
    @NotNull(message = "PS Number is required")
    @Pattern(regexp = "^[0-9]+$", message = "PS Number must be numeric")
    private String psNumber;

    @NotBlank(message = "Requested by name is required")
    private String requestedByName;

    @NotNull(message = "RR Number is required")
    @DecimalMin(value = "0.0", message = "RR Number must be positive")
    private Double rrNumber;

    @NotNull(message = "Employee Type is required")
    private BgvRequest.EmployeeType employeeType;

    // The service requires this for new YET_TO_JOIN requests.
    private String candidateId;

    @NotBlank(message = "Resource Name is required")
    private String resourceName;

    // The service requires this for new LTIM_ASSOCIATES requests.
    private String resourcePsNo;

    @NotNull(message = "Resource Type is required")
    private BgvRequest.ResourceType resourceType;

    @NotNull(message = "Geo Region is required")
    private BgvRequest.GeoRegion geoRegion;

    @NotNull(message = "Country is required")
    private BgvRequest.Country country;

    // Status and review details are editable by administrators.
    @NotNull(message = "Status is required")
    private BgvRequest.RequestStatus status;

    @NotBlank(message = "BGV Initiated By is required")
    private String bgvInitiatedBy;

    private String commentsFromPmo;

    private String bgvStoppedReason;

    @NotNull(message = "Onboarding Type is required")
    private BgvRequest.OnboardingType onboardingType;

    private BgvRequest.Priority priority;

    // These optional dates remain strings to match the existing API and database format.
    private String interimDate; // LocalDate as string (yyyy-MM-dd)
    private String interimStatus; // Interim Completed, In Progress, Pending
    private String finalBgvDate; // LocalDate as string (yyyy-MM-dd)
    private String finalBgvStatus; // Final Completed, In Progress, Pending

    @NotNull(message = "Request Submitted on date is required")
    @PastOrPresent(message = "Request submitted date cannot be in future")
    private LocalDate requestSubmittedOn;

    @NotNull(message = "User Role is required")
    // This field describes the request; it does not grant the caller a role.
    private BgvRequest.UserRole userRole;

}
