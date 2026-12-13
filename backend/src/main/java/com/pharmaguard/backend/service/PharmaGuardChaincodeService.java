package com.pharmaguard.backend.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.hyperledger.fabric.client.CommitException;
import org.hyperledger.fabric.client.Contract;
import org.hyperledger.fabric.client.GatewayException;
import org.hyperledger.fabric.protos.peer.TxValidationCode;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

@Service
public class PharmaGuardChaincodeService {

    private final Contract contract;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Autowired
    public PharmaGuardChaincodeService(Contract contract) {
        this.contract = contract;
    }

    public String createPackage(String packageId, String productId, String batchId, String manufacturer, String manufacturingDate, String expiryDate) throws GatewayException, CommitException {
        return submitTransaction("createPackage", packageId, productId, batchId, manufacturer, manufacturingDate, expiryDate);
    }

    public String transferPackage(String packageId, String expectedCurrentOwner, String newOwner) throws GatewayException, CommitException {
        return submitTransaction("transferPackage", packageId, expectedCurrentOwner, newOwner);
    }

    public String updatePackageState(String packageId, String expectedCurrentOwner, String expectedCurrentState, String newState) throws GatewayException, CommitException {
        return submitTransaction("updatePackageState", packageId, expectedCurrentOwner, expectedCurrentState, newState);
    }

    private String submitTransaction(String functionName, String... args) throws GatewayException, CommitException {
        var proposal = contract.newProposal(functionName)
                .addArguments(args)
                .build();
        var transaction = proposal.endorse();
        byte[] resultBytes = transaction.submit();
        String result = new String(resultBytes, StandardCharsets.UTF_8);

        return formatTransactionResponse(result, transaction.getTransactionId(), TxValidationCode.VALID.name());
    }

    public String queryPackage(String packageId) throws GatewayException {
        byte[] result = contract.evaluateTransaction("queryPackage", packageId);
        return new String(result, StandardCharsets.UTF_8);
    }

    public String verifyPackage(String packageId, String verifyingParty) throws GatewayException {
        byte[] result = contract.evaluateTransaction("verifyPackage", packageId, verifyingParty);
        return new String(result, StandardCharsets.UTF_8);
    }

    private String formatTransactionResponse(String payload, String transactionId, String commitStatus) {
        Map<String, String> body = new LinkedHashMap<>();
        body.put("payload", payload);
        body.put("transactionId", transactionId);
        body.put("commitStatus", commitStatus);
        try {
            return objectMapper.writeValueAsString(body);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Failed to serialize chaincode response", e);
        }
    }
}
