// Written by Tools/spark/configure_network.py; run that to point the app at another server.

#ifndef SPARKNETWORK_H
#define SPARKNETWORK_H

// The app's own network. It has one datacenter, which serves media as well.
#define SPARK_DATACENTER_ID 2
#define SPARK_SERVER_IP "10.0.2.2"
#define SPARK_SERVER_IPV6 0
#define SPARK_SERVER_PORT 10443

#define SPARK_SERVER_FINGERPRINT 0x0000000000000000ULL
#define SPARK_SERVER_KEY \
    "-----BEGIN RSA PUBLIC KEY-----\n" \
    "-----END RSA PUBLIC KEY-----"

#endif
