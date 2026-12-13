package com.pharmaguard.backend.config;

import io.grpc.Grpc;
import io.grpc.ManagedChannel;
import io.grpc.TlsChannelCredentials;
import org.hyperledger.fabric.client.Contract;
import org.hyperledger.fabric.client.Gateway;
import org.hyperledger.fabric.client.Network;
import org.hyperledger.fabric.client.identity.Identities;
import org.hyperledger.fabric.client.identity.Identity;
import org.hyperledger.fabric.client.identity.Signer;
import org.hyperledger.fabric.client.identity.Signers;
import org.hyperledger.fabric.client.identity.X509Identity;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.InvalidKeyException;
import java.security.cert.CertificateException;
import java.util.concurrent.TimeUnit;

@Configuration
public class FabricGatewayConfig {

    @Value("${fabric.network.peer.tls-cert-path}")
    private String tlsCertPath;

    @Value("${fabric.network.peer.endpoint}")
    private String peerEndpoint;

    @Value("${fabric.network.peer.host-override}")
    private String peerHostOverride;

    @Value("${fabric.identity.cert-path}")
    private String certPath;

    @Value("${fabric.identity.key-path}")
    private String keyPath;

    @Value("${fabric.identity.msp-id}")
    private String mspId;

    @Value("${fabric.network.channel.name}")
    private String channelName;

    @Value("${fabric.network.chaincode.name}")
    private String chaincodeName;

    @Bean
    public ManagedChannel managedChannel() throws IOException {
        Path tlsCertFile = Paths.get(tlsCertPath);
        var tlsChannelCredentials = TlsChannelCredentials.newBuilder()
                .trustManager(tlsCertFile.toFile())
                .build();

        return Grpc.newChannelBuilder(peerEndpoint, tlsChannelCredentials)
                .overrideAuthority(peerHostOverride)
                .build();
    }

    @Bean(destroyMethod = "close")
    public Gateway gateway(ManagedChannel managedChannel) throws IOException, CertificateException, InvalidKeyException {
        // IMPORTANT: Hardcoding Org1 Admin identity here is a temporary simplification
        // for connectivity testing. It must be replaced with proper per-role identity
        // and credential management in a later phase.

        Gateway.Builder builder = Gateway.newInstance()
                .identity(newIdentity())
                .signer(newSigner())
                .connection(managedChannel)
                .evaluateOptions(options -> options.withDeadlineAfter(5, TimeUnit.SECONDS))
                .endorseOptions(options -> options.withDeadlineAfter(15, TimeUnit.SECONDS))
                .submitOptions(options -> options.withDeadlineAfter(5, TimeUnit.SECONDS))
                .commitStatusOptions(options -> options.withDeadlineAfter(1, TimeUnit.MINUTES));

        return builder.connect();
    }

    @Bean
    public Network network(Gateway gateway) {
        return gateway.getNetwork(channelName);
    }

    @Bean
    public Contract contract(Network network) {
        return network.getContract(chaincodeName);
    }

    private Identity newIdentity() throws IOException, CertificateException {
        var certReader = Files.newBufferedReader(Paths.get(certPath));
        var certificate = Identities.readX509Certificate(certReader);
        return new X509Identity(mspId, certificate);
    }

    private Signer newSigner() throws IOException, InvalidKeyException {
        Path path = Paths.get(keyPath);
        if (Files.isDirectory(path)) {
            try (var stream = Files.list(path)) {
                path = stream.filter(p -> p.toString().endsWith("_sk")).findFirst().orElseThrow(
                        () -> new IOException("No private key found in directory: " + keyPath)
                );
            }
        }
        var keyReader = Files.newBufferedReader(path);
        var privateKey = Identities.readPrivateKey(keyReader);
        return Signers.newPrivateKeySigner(privateKey);
    }
}
