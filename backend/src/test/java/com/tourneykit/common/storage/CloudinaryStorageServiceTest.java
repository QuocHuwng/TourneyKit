package com.tourneykit.common.storage;

import org.junit.jupiter.api.Test;

import java.util.TreeMap;

import static org.junit.jupiter.api.Assertions.*;

class CloudinaryStorageServiceTest {

    @Test
    void resolvesFromCloudinaryUrl() {
        CloudinaryProperties props = new CloudinaryProperties();
        props.setUrl("cloudinary://1234567890:mySecretKey@demo-cloud");
        props.setFolder("tourneykit");

        assertTrue(props.isConfigured());
        CloudinaryProperties.ResolvedCredentials creds = props.resolve();
        assertEquals("demo-cloud", creds.cloudName());
        assertEquals("1234567890", creds.apiKey());
        assertEquals("mySecretKey", creds.apiSecret());
        assertEquals("tourneykit", creds.folder());
    }

    @Test
    void resolvesFromIndividualProperties() {
        CloudinaryProperties props = new CloudinaryProperties();
        props.setCloudName("tourney-cloud");
        props.setApiKey("key-abc");
        props.setApiSecret("secret-xyz");

        assertTrue(props.isConfigured());
        CloudinaryProperties.ResolvedCredentials creds = props.resolve();
        assertEquals("tourney-cloud", creds.cloudName());
        assertEquals("key-abc", creds.apiKey());
        assertEquals("secret-xyz", creds.apiSecret());
    }

    @Test
    void notConfiguredWhenMissingCredentials() {
        CloudinaryProperties props = new CloudinaryProperties();
        assertFalse(props.isConfigured());

        props.setCloudName("only-cloud");
        assertFalse(props.isConfigured());
    }

    @Test
    void computesOfficialCloudinarySha1Signature() {
        // Official Cloudinary documentation signature test vector
        TreeMap<String, String> params = new TreeMap<>();
        params.put("timestamp", "1315060510");
        params.put("public_id", "sample_image");
        params.put("eager", "w_400,h_300,c_pad|w_260,h_200,c_crop");

        String sig = CloudinaryStorageService.computeSignature(params, "abcd");
        assertEquals("bfd09f95f331f558cbd1320e67aa8d488770583e", sig);
    }
}
