package com.aftercare.aftercareapi.Models.Dto;

import java.util.List;

/** state: CLOSED | ARRIVED | CHECK | GO. Reasons and notices are open string codes; clients ignore the ones they do not know. */
public record DeskStateDTO(String state, List<String> reasons, List<String> notices) {
}
