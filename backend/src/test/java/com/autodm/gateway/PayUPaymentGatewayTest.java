package com.autodm.gateway;

import com.autodm.config.PaymentProperties;
import com.autodm.dto.PaymentGatewayRequest;
import com.autodm.dto.PayuCallbackPayload;
import com.autodm.enums.PaymentStatus;
import com.autodm.enums.PayuEnvironment;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.ObjectMapper;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;
import static org.springframework.http.HttpMethod.POST;

class PayUPaymentGatewayTest {

    private PaymentProperties.Payu properties;
    private MockRestServiceServer server;
    private PayUPaymentGateway gateway;

    @BeforeEach
    void setUp() {
        properties = configuredProperties(PayuEnvironment.TEST);
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        gateway = new PayUPaymentGateway(builder.build(), properties, new ObjectMapper());
    }

    @Test
    void generatesStandardHostedCheckoutFieldsAndFormatsMinorUnitsAsRupees() {
        var initiation = gateway.initiate(request(1234L));

        assertEquals("https://test.payu.in/_payment", initiation.checkoutUrl());
        assertEquals("txn-123", initiation.providerTransactionReference());
        assertEquals("12.34", initiation.checkoutFields().get("amount"));
        assertFalse(initiation.checkoutFields().containsKey("api_version"));
        assertEquals("test-key", initiation.checkoutFields().get("key"));
        assertEquals("9876543210", initiation.checkoutFields().get("phone"));
        assertEquals("https://creatorflow.example/payu/success",
                initiation.checkoutFields().get("surl"));
        assertEquals("https://creatorflow.example/payu/failure",
                initiation.checkoutFields().get("furl"));
        assertEquals(
                "fef05d8836e93d2b03217fbdfbd9d9bc08f3c5cd7c5af7b5c696a156e6f6b2c1"
                        + "938397c058eedb2c30c81bc1b3c57711bbc021399e806d400533d12b46eed439",
                initiation.checkoutFields().get("hash")
        );
        assertFalse(initiation.checkoutFields().containsValue("test-salt"));
    }

    @Test
    void matchesOfficialPayuHostedCheckoutHashVectorAndTrimsInputWhitespace() {
        assertEquals(
                "d4827a144f30e86ab10f9413320895c2dcf0e3a8956bbb76a4d7e3e2c2817281"
                        + "ab58566fcf296024ecd70e0699ed8a9531dd4087ab8f6bf3b33c131b6155d993",
                PayuHashGenerator.paymentRequestHash(
                        "gtKFFx", "T931014", "10.00", "iPhone", "PayU", "test@example.com", "eCwWELxi"
                )
        );

        PaymentGatewayRequest padded = new PaymentGatewayRequest(
                " txn-123 ", 1234L, "INR", PaymentStatus.PENDING,
                " Plan ", " Ava ", " ava@example.test ", "9876543210"
        );
        var cleanInitiation = gateway.initiate(request(1234L));
        var paddedInitiation = gateway.initiate(padded);

        assertEquals(cleanInitiation.checkoutFields().get("hash"), paddedInitiation.checkoutFields().get("hash"));
        assertEquals("Plan", paddedInitiation.checkoutFields().get("productinfo"));
        assertEquals("Ava", paddedInitiation.checkoutFields().get("firstname"));
        assertEquals("ava@example.test", paddedInitiation.checkoutFields().get("email"));
        assertEquals("9876543210", paddedInitiation.checkoutFields().get("phone"));
    }

    @Test
    void usesProductionCheckoutEndpointAndCredentialsOnlyWhenSelected() {
        properties.setEnvironment(PayuEnvironment.PRODUCTION);

        var initiation = gateway.initiate(request(1L));

        assertEquals("https://secure.payu.in/_payment", initiation.checkoutUrl());
        assertEquals("production-key", initiation.checkoutFields().get("key"));
        assertEquals("0.01", initiation.checkoutFields().get("amount"));
        assertEquals("https://creatorflow.example/live/success",
                initiation.checkoutFields().get("surl"));
    }

    @Test
    void rejectsUnsupportedCurrencyAndMissingPayuCustomerFields() {
        PaymentGatewayRequest usd = new PaymentGatewayRequest(
                "txn-123", 1234L, "USD", PaymentStatus.PENDING,
                "Plan", "Ava", "ava@example.test", "9876543210"
        );
        PaymentGatewayRequest noPhone = new PaymentGatewayRequest(
                "txn-123", 1234L, "INR", PaymentStatus.PENDING,
                "Plan", "Ava", "ava@example.test", null
        );

        assertThrows(IllegalArgumentException.class, () -> gateway.initiate(usd));
        assertThrows(IllegalArgumentException.class, () -> gateway.initiate(noPhone));
    }

    @Test
    void rejectsUnsupportedZeroAmountAndDelimiterInjection() {
        assertThrows(IllegalArgumentException.class, () -> gateway.initiate(request(0L)));
        assertThrows(IllegalArgumentException.class, () -> gateway.initiate(
                new PaymentGatewayRequest(
                        "txn-123", 100L, "INR", PaymentStatus.PENDING,
                        "Plan|tampered", "Ava", "ava@example.test", "9876543210"
                )
        ));
        assertThrows(IllegalArgumentException.class, () -> gateway.initiate(
                new PaymentGatewayRequest(
                        "t".repeat(26), 100L, "INR", PaymentStatus.PENDING,
                        "Plan", "Ava", "ava@example.test", "9876543210"
                )
        ));
    }

    @Test
    void refusesToInitiateWhenConfigurationIsIncomplete() {
        PaymentProperties.Payu incomplete = new PaymentProperties.Payu();
        PayUPaymentGateway unconfigured =
                new PayUPaymentGateway(RestClient.create(), incomplete, new ObjectMapper());

        assertFalse(unconfigured.isConfigured());
        assertThrows(IllegalStateException.class, () -> unconfigured.initiate(request(1234L)));
    }

    @Test
    void verifiesPaymentStatusAndMatchesTransactionAndAmount() {
        server.expect(requestTo("https://test.payu.in/merchant/postservice?form=2"))
                .andExpect(method(POST))
                .andExpect(header("Content-Type", MediaType.APPLICATION_FORM_URLENCODED_VALUE))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("command=verify_payment")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("var1=txn-123")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString(
                        "hash=af2ed1e90c92fc652758d95f92451ad6793727621101d7c9b79f47fc24040d98"
                                + "d119b4bd52531d8ce2632378d9242379817a1d21f9469d67db163ae8d70cecdf"
                )))
                .andRespond(withSuccess("""
                        {
                          "status": 1,
                          "transaction_details": {
                            "txn-123": {
                              "txnid": "txn-123",
                              "amt": "12.34",
                              "status": "success"
                            }
                          }
                        }
                        """, MediaType.APPLICATION_JSON));

        assertEquals(PaymentStatus.SUCCEEDED, gateway.verify(request(1234L)));
        server.verify();
    }

    @Test
    void selectsProductionVerificationEndpoint() {
        properties.setEnvironment(PayuEnvironment.PRODUCTION);
        server.expect(requestTo("https://info.payu.in/merchant/postservice?form=2"))
                .andExpect(method(POST))
                .andRespond(withSuccess("""
                        {
                          "status": 1,
                          "transaction_details": {
                            "txn-123": {
                              "txnid": "txn-123",
                              "amt": "0.01",
                              "status": "pending"
                            }
                          }
                        }
                        """, MediaType.APPLICATION_JSON));

        assertEquals(PaymentStatus.PENDING, gateway.verify(request(1L)));
        server.verify();
    }

    @Test
    void treatsNotFoundAsPendingAndRejectsMismatchedAmount() {
        server.expect(requestTo("https://test.payu.in/merchant/postservice?form=2"))
                .andRespond(withSuccess("""
                        {"status":0,"transaction_details":{"txn-123":{"status":"Not Found"}}}
                        """, MediaType.APPLICATION_JSON));
        assertEquals(PaymentStatus.PENDING, gateway.verify(request(1234L)));
        server.verify();
        server.reset();

        server.expect(requestTo("https://test.payu.in/merchant/postservice?form=2"))
                .andRespond(withSuccess("""
                        {
                          "status": 1,
                          "transaction_details": {
                            "txn-123": {
                              "txnid": "txn-123",
                              "amt": "12.35",
                              "status": "success"
                            }
                          }
                        }
                        """, MediaType.APPLICATION_JSON));
        assertThrows(IllegalStateException.class, () -> gateway.verify(request(1234L)));
        server.verify();
    }

    @Test
    void mapsVerifiedFailureAndCancellationStatuses() {
        server.expect(requestTo("https://test.payu.in/merchant/postservice?form=2"))
                .andRespond(withSuccess("""
                        {
                          "status": 1,
                          "transaction_details": {
                            "txn-123": {
                              "txnid": "txn-123",
                              "amt": "12.34",
                              "status": "failure"
                            }
                          }
                        }
                        """, MediaType.APPLICATION_JSON));
        assertEquals(PaymentStatus.FAILED, gateway.verify(request(1234L)));
        server.verify();
        server.reset();

        server.expect(requestTo("https://test.payu.in/merchant/postservice?form=2"))
                .andRespond(withSuccess("""
                        {
                          "status": 1,
                          "transaction_details": {
                            "txn-123": {
                              "txnid": "txn-123",
                              "amt": "12.34",
                              "status": "userCancelled"
                            }
                          }
                        }
                        """, MediaType.APPLICATION_JSON));
        assertEquals(PaymentStatus.CANCELLED, gateway.verify(request(1234L)));
        server.verify();
        server.reset();

        server.expect(requestTo("https://test.payu.in/merchant/postservice?form=2"))
                .andRespond(withSuccess("""
                        {
                          "status": 1,
                          "transaction_details": {
                            "txn-123": {
                              "txnid": "txn-123",
                              "amt": "12.34",
                              "status": "dropped"
                            }
                          }
                        }
                        """, MediaType.APPLICATION_JSON));
        assertEquals(PaymentStatus.FAILED, gateway.verify(request(1234L)));
        server.verify();
        server.reset();

        server.expect(requestTo("https://test.payu.in/merchant/postservice?form=2"))
                .andRespond(withSuccess("""
                        {
                          "status": 1,
                          "transaction_details": {
                            "txn-123": {
                              "txnid": "txn-123",
                              "amt": "12.34",
                              "status": "expired"
                            }
                          }
                        }
                        """, MediaType.APPLICATION_JSON));
        assertEquals(PaymentStatus.CANCELLED, gateway.verify(request(1234L)));
        server.verify();
        server.reset();

        server.expect(requestTo("https://test.payu.in/merchant/postservice?form=2"))
                .andRespond(withSuccess("""
                        {
                          "status": 1,
                          "transaction_details": {
                            "txn-123": {
                              "txnid": "txn-123",
                              "amt": "12.34",
                              "status": "pending",
                              "unmappedstatus": "dropped"
                            }
                          }
                        }
                        """, MediaType.APPLICATION_JSON));
        assertEquals(PaymentStatus.FAILED, gateway.verify(request(1234L)));
        server.verify();
        server.reset();

        server.expect(requestTo("https://test.payu.in/merchant/postservice?form=2"))
                .andRespond(withSuccess("""
                        {
                          "status": 1,
                          "transaction_details": {
                            "txn-123": {
                              "txnid": "txn-123",
                              "amt": "12.34",
                              "status": "pending",
                              "unmappedstatus": "auth"
                            }
                          }
                        }
                        """, MediaType.APPLICATION_JSON));
        assertEquals(PaymentStatus.PENDING, gateway.verify(request(1234L)));
        server.verify();
        server.reset();

        server.expect(requestTo("https://test.payu.in/merchant/postservice?form=2"))
                .andRespond(withSuccess("""
                        {
                          "status": 1,
                          "transaction_details": {
                            "txn-123": {
                              "txnid": "txn-123",
                              "amt": "12.34",
                              "status": "pending",
                              "unmappedstatus": "in progress"
                            }
                          }
                        }
                        """, MediaType.APPLICATION_JSON));
        var inProgressOutcome = gateway.verifyDetailed(request(1234L), PayuEnvironment.TEST);
        assertEquals(PaymentStatus.PENDING, inProgressOutcome.status());
        assertTrue(inProgressOutcome.knownToGateway());
        server.verify();
    }

    @Test
    void reportsProviderErrorsAndTimeoutsWithoutResponseBodies() {
        server.expect(requestTo("https://test.payu.in/merchant/postservice?form=2"))
                .andRespond(withServerError());
        IllegalStateException httpError =
                assertThrows(IllegalStateException.class, () -> gateway.verify(request(1234L)));
        assertEquals("PayU verification request failed", httpError.getMessage());
        server.verify();
        server.reset();

        server.expect(requestTo("https://test.payu.in/merchant/postservice?form=2"))
                .andRespond(request -> {
                    throw new ResourceAccessException("simulated timeout");
                });
        IllegalStateException timeout =
                assertThrows(IllegalStateException.class, () -> gateway.verify(request(1234L)));
        assertEquals("PayU verification request failed", timeout.getMessage());
        server.verify();
    }

    @Test
    void hashesGeneralVerificationRequestsWithTheDocumentedFormula() {
        assertEquals(
                "af2ed1e90c92fc652758d95f92451ad6793727621101d7c9b79f47fc24040d98"
                        + "d119b4bd52531d8ce2632378d9242379817a1d21f9469d67db163ae8d70cecdf",
                PayuHashGenerator.verifyPaymentHash("test-key", "txn-123", "test-salt")
        );
    }

    @Test
    void validatesReverseResponseHashWithConstantTimeComparisonAndEnvironment() {
        PaymentProperties.Payu properties = configuredProperties(PayuEnvironment.TEST);
        PayUPaymentGateway gateway = new PayUPaymentGateway(RestClient.create(), properties, new ObjectMapper());

        String validHash = PayuHashGenerator.paymentResponseHash(
                "test-salt", "success", "u5", "u4", "u3", "u2", "u1",
                "ava@example.test", "Ava", "Plan", "12.34", "txn-123", "test-key", "1.00"
        );
        PayuCallbackPayload payload = new PayuCallbackPayload(
                "test-key", "txn-123", "12.34", "Plan", "Ava", "ava@example.test",
                "success", validHash.toUpperCase(java.util.Locale.ROOT), "mih-1", "INR", "1.00",
                "u1", "u2", "u3", "u4", "u5"
        );

        assertTrue(gateway.isValidReverseHash(payload, PayuEnvironment.TEST));
        assertFalse(gateway.isValidReverseHash(payload, PayuEnvironment.PRODUCTION));
        assertTrue(gateway.matchesMerchantKey("test-key", PayuEnvironment.TEST));
        assertFalse(gateway.matchesMerchantKey("test-key", PayuEnvironment.PRODUCTION));

        PayuCallbackPayload tampered = new PayuCallbackPayload(
                "test-key", "txn-123", "1.00", "Plan", "Ava", "ava@example.test",
                "success", validHash, "mih-1", "INR", "1.00",
                "u1", "u2", "u3", "u4", "u5"
        );
        assertFalse(gateway.isValidReverseHash(tampered, PayuEnvironment.TEST));
    }

    private static PaymentGatewayRequest request(long amountMinor) {
        return new PaymentGatewayRequest(
                "txn-123",
                amountMinor,
                "INR",
                PaymentStatus.PENDING,
                "Plan",
                "Ava",
                "ava@example.test",
                "9876543210"
        );
    }

    private static PaymentProperties.Payu configuredProperties(PayuEnvironment environment) {
        PaymentProperties.Payu configured = new PaymentProperties.Payu();
        configured.setEnvironment(environment);
        configured.setTestKey("test-key");
        configured.setTestSalt("test-salt");
        configured.setProductionKey("production-key");
        configured.setProductionSalt("production-salt");
        configured.setTestSuccessUrl("https://creatorflow.example/payu/success");
        configured.setTestFailureUrl("https://creatorflow.example/payu/failure");
        configured.setProductionSuccessUrl("https://creatorflow.example/live/success");
        configured.setProductionFailureUrl("https://creatorflow.example/live/failure");
        return configured;
    }
}
