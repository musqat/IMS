package com.ims.counterparty.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CounterpartyRequest(
        @NotBlank @Size(max = 100) String name
) {}
