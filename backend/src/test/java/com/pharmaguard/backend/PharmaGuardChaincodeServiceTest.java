package com.pharmaguard.backend;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.protobuf.Any;
import com.google.protobuf.ByteString;
import com.pharmaguard.backend.exception.ChaincodeExceptionHandler;
import com.pharmaguard.backend.service.PharmaGuardChaincodeService;
import io.grpc.Grpc;
import io.grpc.InsecureChannelCredentials;
import io.grpc.InsecureServerCredentials;
import io.grpc.ManagedChannel;
import io.grpc.Server;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import io.grpc.protobuf.StatusProto;
import io.grpc.stub.StreamObserver;
import org.hyperledger.fabric.client.CommitException;
import org.hyperledger.fabric.client.CommitStatusException;
import org.hyperledger.fabric.client.Contract;
import org.hyperledger.fabric.client.EndorseException;
import org.hyperledger.fabric.client.Gateway;
import org.hyperledger.fabric.client.identity.Identity;
import org.hyperledger.fabric.protos.common.ChannelHeader;
import org.hyperledger.fabric.protos.common.Envelope;
import org.hyperledger.fabric.protos.common.Header;
import org.hyperledger.fabric.protos.common.Payload;
import org.hyperledger.fabric.protos.gateway.CommitStatusResponse;
import org.hyperledger.fabric.protos.gateway.EndorseRequest;
import org.hyperledger.fabric.protos.gateway.EndorseResponse;
import org.hyperledger.fabric.protos.gateway.ErrorDetail;
import org.hyperledger.fabric.protos.gateway.GatewayGrpc;
import org.hyperledger.fabric.protos.gateway.SignedCommitStatusRequest;
import org.hyperledger.fabric.protos.gateway.SubmitRequest;
import org.hyperledger.fabric.protos.gateway.SubmitResponse;
import org.hyperledger.fabric.protos.peer.ChaincodeAction;
import org.hyperledger.fabric.protos.peer.ChaincodeActionPayload;
import org.hyperledger.fabric.protos.peer.ChaincodeEndorsedAction;
import org.hyperledger.fabric.protos.peer.ChaincodeInvocationSpec;
import org.hyperledger.fabric.protos.peer.ChaincodeProposalPayload;
import org.hyperledger.fabric.protos.peer.Proposal;
import org.hyperledger.fabric.protos.peer.ProposalResponsePayload;
import org.hyperledger.fabric.protos.peer.Response;
import org.hyperledger.fabric.protos.peer.Transaction;
import org.hyperledger.fabric.protos.peer.TransactionAction;
import org.hyperledger.fabric.protos.peer.TxValidationCode;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Direct SDK-backed tests for PharmaGuardChaincodeService using a local gRPC GatewayImplBase
 * server and real fabric-gateway Contract/Proposal/Transaction/CommitException types.
 */
class PharmaGuardChaincodeServiceTest {

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final ChaincodeExceptionHandler exceptionHandler = new ChaincodeExceptionHandler();

    private FakeGatewayService fakeGateway;
    private Server server;
    private ManagedChannel channel;
    private Gateway gateway;
    private PharmaGuardChaincodeService service;

    @BeforeEach
    void setUp() throws Exception {
        fakeGateway = new FakeGatewayService();
        server = Grpc.newServerBuilderForPort(0, InsecureServerCredentials.create())
                .addService(fakeGateway)
                .build()
                .start();
        channel = Grpc.newChannelBuilderForAddress("127.0.0.1", server.getPort(), InsecureChannelCredentials.create())
                .build();

        Identity identity = new Identity() {
            @Override
            public String getMspId() {
                return "Org1MSP";
            }

            @Override
            public byte[] getCredentials() {
                return "test-identity-cert".getBytes(StandardCharsets.UTF_8);
            }
        };

        gateway = Gateway.newInstance()
                .connection(channel)
                .identity(identity)
                .signer(digest -> new byte[]{1, 2, 3})
                .connect();
        Contract contract = gateway.getNetwork("pharmaguard-channel").getContract("pharmaguard");
        service = new PharmaGuardChaincodeService(contract);
    }

    @AfterEach
    void tearDown() throws Exception {
        if (gateway != null) {
            gateway.close();
        }
        if (channel != null) {
            channel.shutdownNow().awaitTermination(5, TimeUnit.SECONDS);
        }
        if (server != null) {
            server.shutdownNow().awaitTermination(5, TimeUnit.SECONDS);
        }
    }

    @Test
    void allWriteMethods_validCommit_returnValidJsonAndSubmitExactArguments() throws Exception {
        fakeGateway.setCommitCode(TxValidationCode.VALID);
        fakeGateway.setResponsePayload("{\"packageId\":\"PKG-1\",\"currentState\":\"REGISTERED\"}");

        String createResp = service.createPackage(
                "PKG-1", "PROD-1", "BATCH-1", "Test Manufacturer Org", "2026-11-28", "2028-11-28"
        );
        JsonNode createNode = objectMapper.readTree(createResp);
        assertEquals("VALID", createNode.get("commitStatus").asText());
        assertEquals("{\"packageId\":\"PKG-1\",\"currentState\":\"REGISTERED\"}", createNode.get("payload").asText());
        assertTrue(!createNode.get("transactionId").asText().isEmpty());
        assertEquals(
                List.of("createPackage", "PKG-1", "PROD-1", "BATCH-1", "Test Manufacturer Org", "2026-11-28", "2028-11-28"),
                fakeGateway.lastSubmittedArgs.get()
        );

        fakeGateway.setResponsePayload("{\"packageId\":\"PKG-1\",\"currentOwner\":\"Test Distributor Org\"}");
        String transferResp = service.transferPackage("PKG-1", "Test Manufacturer Org", "Test Distributor Org");
        assertEquals("VALID", objectMapper.readTree(transferResp).get("commitStatus").asText());
        assertEquals(
                List.of("transferPackage", "PKG-1", "Test Manufacturer Org", "Test Distributor Org"),
                fakeGateway.lastSubmittedArgs.get()
        );

        fakeGateway.setResponsePayload("{\"packageId\":\"PKG-1\",\"currentState\":\"MANUFACTURED\"}");
        String updateResp = service.updatePackageState("PKG-1", "Test Manufacturer Org", "REGISTERED", "MANUFACTURED");
        assertEquals("VALID", objectMapper.readTree(updateResp).get("commitStatus").asText());
        assertEquals(
                List.of("updatePackageState", "PKG-1", "Test Manufacturer Org", "REGISTERED", "MANUFACTURED"),
                fakeGateway.lastSubmittedArgs.get()
        );
    }

    @Test
    void mvccReadConflict_allWriteMethodsThrowRealCommitExceptionAndMapToHttp409() {
        fakeGateway.setCommitCode(TxValidationCode.MVCC_READ_CONFLICT);

        CommitException createEx = assertThrows(CommitException.class, () ->
                service.createPackage("PKG-MVCC-1", "P1", "B1", "Test Manufacturer Org", "2026-11-28", "2028-11-28"));
        assertEquals(TxValidationCode.MVCC_READ_CONFLICT, createEx.getCode());
        assertEquals(HttpStatus.CONFLICT, exceptionHandler.handleCommitException(createEx).getStatusCode());

        CommitException transferEx = assertThrows(CommitException.class, () ->
                service.transferPackage("PKG-MVCC-1", "Test Manufacturer Org", "Test Distributor Org"));
        assertEquals(TxValidationCode.MVCC_READ_CONFLICT, transferEx.getCode());
        assertEquals(HttpStatus.CONFLICT, exceptionHandler.handleCommitException(transferEx).getStatusCode());

        CommitException updateEx = assertThrows(CommitException.class, () ->
                service.updatePackageState("PKG-MVCC-1", "Test Manufacturer Org", "REGISTERED", "MANUFACTURED"));
        assertEquals(TxValidationCode.MVCC_READ_CONFLICT, updateEx.getCode());
        ResponseEntity<Map<String, String>> httpResp = exceptionHandler.handleCommitException(updateEx);
        assertEquals(HttpStatus.CONFLICT, httpResp.getStatusCode());
        assertTrue(httpResp.getBody().get("details").contains(updateEx.getTransactionId()));
    }

    @Test
    void phantomReadConflict_allWriteMethodsThrowRealCommitExceptionAndMapToHttp409() {
        fakeGateway.setCommitCode(TxValidationCode.PHANTOM_READ_CONFLICT);

        CommitException createEx = assertThrows(CommitException.class, () ->
                service.createPackage("PKG-PHANTOM-1", "P1", "B1", "Test Manufacturer Org", "2026-11-28", "2028-11-28"));
        assertEquals(TxValidationCode.PHANTOM_READ_CONFLICT, createEx.getCode());
        assertEquals(HttpStatus.CONFLICT, exceptionHandler.handleCommitException(createEx).getStatusCode());

        CommitException transferEx = assertThrows(CommitException.class, () ->
                service.transferPackage("PKG-PHANTOM-1", "Test Manufacturer Org", "Test Distributor Org"));
        assertEquals(TxValidationCode.PHANTOM_READ_CONFLICT, transferEx.getCode());
        assertEquals(HttpStatus.CONFLICT, exceptionHandler.handleCommitException(transferEx).getStatusCode());

        CommitException updateEx = assertThrows(CommitException.class, () ->
                service.updatePackageState("PKG-PHANTOM-1", "Test Manufacturer Org", "REGISTERED", "MANUFACTURED"));
        assertEquals(TxValidationCode.PHANTOM_READ_CONFLICT, updateEx.getCode());
        assertEquals(HttpStatus.CONFLICT, exceptionHandler.handleCommitException(updateEx).getStatusCode());
    }

    @Test
    void otherInvalidCommitStatuses_neverReturnSuccessAndMapToServiceUnavailable() {
        fakeGateway.setCommitCode(TxValidationCode.ENDORSEMENT_POLICY_FAILURE);

        CommitException updateEx = assertThrows(CommitException.class, () ->
                service.updatePackageState("PKG-EPF-1", "Test Manufacturer Org", "REGISTERED", "MANUFACTURED"));
        assertEquals(TxValidationCode.ENDORSEMENT_POLICY_FAILURE, updateEx.getCode());
        ResponseEntity<Map<String, String>> resp = exceptionHandler.handleCommitException(updateEx);
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, resp.getStatusCode());
        assertTrue(resp.getBody().get("details").contains("ENDORSEMENT_POLICY_FAILURE"));
    }

    @Test
    void transportAndEndorseErrors_propagateToIntendedHandlers() {
        fakeGateway.setEndorseError("chaincode response 500, State update rejected: stale owner precondition mismatch");
        EndorseException endorseEx = assertThrows(EndorseException.class, () ->
                service.updatePackageState("PKG-END-1", "Test Manufacturer Org", "REGISTERED", "MANUFACTURED"));
        ResponseEntity<Map<String, String>> conflictResp = exceptionHandler.handleEndorseException(endorseEx);
        assertEquals(HttpStatus.CONFLICT, conflictResp.getStatusCode());

        fakeGateway.clearEndorseError();
        fakeGateway.setCommitStatusError(Status.UNAVAILABLE.withDescription("commit status stream interrupted"));
        CommitStatusException commitStatusEx = assertThrows(CommitStatusException.class, () ->
                service.createPackage("PKG-CS-1", "P1", "B1", "Test Manufacturer Org", "2026-11-28", "2028-11-28"));
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE,
                exceptionHandler.handleCommitStatusException(commitStatusEx).getStatusCode());
    }

    private static final class FakeGatewayService extends GatewayGrpc.GatewayImplBase {
        private final AtomicReference<List<String>> lastSubmittedArgs = new AtomicReference<>(List.of());
        private volatile TxValidationCode commitCode = TxValidationCode.VALID;
        private volatile String responsePayload = "{}";
        private volatile String endorseErrorMessage = null;
        private volatile Status commitStatusError = null;

        void setCommitCode(TxValidationCode commitCode) {
            this.commitCode = commitCode;
        }

        void setResponsePayload(String responsePayload) {
            this.responsePayload = responsePayload;
        }

        void setEndorseError(String endorseErrorMessage) {
            this.endorseErrorMessage = endorseErrorMessage;
        }

        void clearEndorseError() {
            this.endorseErrorMessage = null;
        }

        void setCommitStatusError(Status commitStatusError) {
            this.commitStatusError = commitStatusError;
        }

        @Override
        public void endorse(EndorseRequest request, StreamObserver<EndorseResponse> responseObserver) {
            String err = endorseErrorMessage;
            if (err != null) {
                ErrorDetail detail = ErrorDetail.newBuilder()
                        .setAddress("peer0.org1.example.com:7051")
                        .setMspId("Org1MSP")
                        .setMessage(err)
                        .build();
                com.google.rpc.Status rpcStatus = com.google.rpc.Status.newBuilder()
                        .setCode(io.grpc.Status.Code.ABORTED.value())
                        .setMessage("failed to endorse transaction")
                        .addDetails(Any.pack(detail))
                        .build();
                responseObserver.onError(StatusProto.toStatusRuntimeException(rpcStatus));
                return;
            }

            try {
                Proposal proposal = Proposal.parseFrom(request.getProposedTransaction().getProposalBytes());
                ChaincodeProposalPayload cpp = ChaincodeProposalPayload.parseFrom(proposal.getPayload());
                ChaincodeInvocationSpec cis = ChaincodeInvocationSpec.parseFrom(cpp.getInput());
                List<String> args = new ArrayList<>();
                for (ByteString arg : cis.getChaincodeSpec().getInput().getArgsList()) {
                    args.add(arg.toStringUtf8());
                }
                lastSubmittedArgs.set(List.copyOf(args));

                ChaincodeAction action = ChaincodeAction.newBuilder()
                        .setResponse(Response.newBuilder()
                                .setStatus(200)
                                .setPayload(ByteString.copyFromUtf8(responsePayload))
                                .build())
                        .build();
                ProposalResponsePayload prp = ProposalResponsePayload.newBuilder()
                        .setExtension(action.toByteString())
                        .build();
                ChaincodeActionPayload cap = ChaincodeActionPayload.newBuilder()
                        .setAction(ChaincodeEndorsedAction.newBuilder()
                                .setProposalResponsePayload(prp.toByteString())
                                .build())
                        .build();
                Transaction tx = Transaction.newBuilder()
                        .addActions(TransactionAction.newBuilder()
                                .setPayload(cap.toByteString())
                                .build())
                        .build();
                ChannelHeader ch = ChannelHeader.newBuilder()
                        .setChannelId("pharmaguard-channel")
                        .setTxId(request.getTransactionId())
                        .build();
                Payload payload = Payload.newBuilder()
                        .setHeader(Header.newBuilder().setChannelHeader(ch.toByteString()).build())
                        .setData(tx.toByteString())
                        .build();
                Envelope envelope = Envelope.newBuilder()
                        .setPayload(payload.toByteString())
                        .build();

                responseObserver.onNext(EndorseResponse.newBuilder()
                        .setPreparedTransaction(envelope)
                        .build());
                responseObserver.onCompleted();
            } catch (Exception e) {
                responseObserver.onError(new StatusRuntimeException(Status.INTERNAL.withDescription(e.getMessage())));
            }
        }

        @Override
        public void submit(SubmitRequest request, StreamObserver<SubmitResponse> responseObserver) {
            responseObserver.onNext(SubmitResponse.getDefaultInstance());
            responseObserver.onCompleted();
        }

        @Override
        public void commitStatus(SignedCommitStatusRequest request, StreamObserver<CommitStatusResponse> responseObserver) {
            Status statusErr = commitStatusError;
            if (statusErr != null) {
                responseObserver.onError(new StatusRuntimeException(statusErr));
                return;
            }
            responseObserver.onNext(CommitStatusResponse.newBuilder()
                    .setResult(commitCode)
                    .setBlockNumber(42L)
                    .build());
            responseObserver.onCompleted();
        }
    }
}
