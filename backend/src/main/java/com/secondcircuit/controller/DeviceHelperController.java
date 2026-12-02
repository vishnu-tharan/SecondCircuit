package com.secondcircuit.controller;

import com.secondcircuit.dto.AiDtos;
import com.secondcircuit.service.DeviceHelperService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/ai")
public class DeviceHelperController {

    private final DeviceHelperService helper;

    public DeviceHelperController(DeviceHelperService helper) {
        this.helper = helper;
    }

    @PostMapping("/device-helper")
    public AiDtos.DeviceSuggestion suggestDevice(@Valid @RequestBody AiDtos.DevicePrompt input) {
        return helper.suggest(input.description());
    }
}
