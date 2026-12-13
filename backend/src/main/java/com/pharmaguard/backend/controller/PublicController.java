package com.pharmaguard.backend.controller;

import com.pharmaguard.backend.service.PharmaGuardChaincodeService;
import org.hyperledger.fabric.client.GatewayException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/public")
public class PublicController {

    private final PharmaGuardChaincodeService chaincodeService;

    @Autowired
    public PublicController(PharmaGuardChaincodeService chaincodeService) {
        this.chaincodeService = chaincodeService;
    }

    @GetMapping("/verify/{packageId}")
    public ResponseEntity<String> publicVerifyPackage(@PathVariable String packageId, @RequestParam(required = false, defaultValue = "") String verifyingParty) throws GatewayException {
        String result = chaincodeService.verifyPackage(packageId, verifyingParty);
        return ResponseEntity.ok(result);
    }
}
