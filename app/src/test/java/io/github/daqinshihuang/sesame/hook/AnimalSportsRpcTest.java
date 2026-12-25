package io.github.daqinshihuang.sesame.hook;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;

import org.json.JSONObject;
import org.junit.Test;

public class AnimalSportsRpcTest {

    @Test
    public void usesHostLoginWithoutStaleExternalSsoToken() throws Exception {
        JSONObject headers = AnimalSportsRpc.buildHeaders();

        assertEquals("version=2", headers.getString("alty_ext"));
        assertFalse(headers.has("alty_sso_token"));
    }
}
