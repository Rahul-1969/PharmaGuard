#!/bin/bash
export PATH="/mnt/d/PharmaGuard/blockchain/fabric-samples/bin:$PATH"
cd /mnt/d/PharmaGuard/blockchain/fabric-samples/test-network
# Committed chaincode definition: v1.1 sequence 2
./network.sh deployCC -c pharmaguard-channel -ccn pharmaguard -ccp ../../chaincode/pharmaguard-contract -ccl java -ccv 1.2 -ccs 3
