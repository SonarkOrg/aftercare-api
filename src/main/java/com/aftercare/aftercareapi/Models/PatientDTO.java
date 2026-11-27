package com.aftercare.aftercareapi.Models;

import com.aftercare.aftercareapi.Enums.ContactConsent;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.ToString;

import java.time.LocalDate;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PatientDTO {

    private Long id;
    @NotBlank
    @Size(max = 255)
    private String firstName;
    @NotBlank
    @Size(max = 255)
    private String lastName;
    /** Optional (phase 1B); blank is stored as null. */
    @Email
    @Size(max = 255)
    private String email;
    @Size(max = 255)
    private String phone;
    @Size(max = 255)
    private String gender;
    /** Optional; city, state and zip are optional too. */
    @Valid
    private Address address;
    /** Optional; validated against the business clock in the service (past, not before 1900-01-01). */
    @ToString.Exclude
    private LocalDate dateOfBirth;
    /** Output only (desk consent, spec 5.6): ignored on input and by the mapper; changed only through contact-consent / contact-preferences. */
    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private ContactConsent contactConsent;

    //TODO Move to utilityClass
    public void convertGender(String gender){
        if(gender.equalsIgnoreCase("m")){
            this.gender = "male";
        }

        if(gender.equalsIgnoreCase("f")){
            this.gender = "female";
        }
    }
}
