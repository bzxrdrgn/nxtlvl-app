package com.lmscrm;

import com.lmscrm.domain.*;
import com.lmscrm.finik.FinikService;
import com.lmscrm.finik.FinikSigner;
import com.lmscrm.repository.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.core.io.ClassPathResource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Finik QR checkout. The signatures in src/test/resources/finik were made with Finik's own Node package
 * (@mancho.devs/authorizer 2.12.8) and the test key there, so these tests prove our signing matches theirs.
 */
@SpringBootTest
@AutoConfigureMockMvc
class FinikPaymentTests {

    @Autowired MockMvc mvc;
    @Autowired CourseRepository courses;
    @Autowired AppUserRepository users;
    @Autowired OnlinePaymentRepository online;
    @Autowired EnrollmentRepository enrollments;
    @Autowired PaymentRepository payments;
    @Autowired FinikService finik;

    static final RequestPostProcessor CHEN = user("chen@student.local").roles("STUDENT");
    static final RequestPostProcessor ADMIN = user("admin@lms.local").roles("ADMIN");

    static String res(String name) throws Exception {
        return new ClassPathResource("finik/" + name).getContentAsString(StandardCharsets.UTF_8);
    }

    Course course(String title) {
        return courses.findAllByOrderByTitleAsc().stream().filter(c -> c.getTitle().equals(title)).findFirst().orElseThrow();
    }

    @Test
    void createPaymentSignatureMatchesFiniksOwnPackage() throws Exception {
        // Same request the Node package signed: body keys in any order there, sorted here.
        String body = paymentBodyForTest();
        assertThat(body).isEqualTo("{\"Amount\":1500.5,\"CardType\":\"FINIK_QR\",\"Data\":{\"accountId\":\"acc-1\",\"name_en\":\"NXTLVL APP\","
                + "\"webhookUrl\":\"https://x.example/finik/webhook\"},\"PaymentId\":\"PID\",\"RedirectUrl\":\"https://x.example/student/payments/PID\"}");
        Map<String, String> h = new TreeMap<>(Map.of("x-api-key", "k123", "x-api-timestamp", "1766300000000"));
        String ours = FinikSigner.sign(FinikSigner.canonical("POST", "/v1/payment", "beta.api.acquiring.averspay.kg", h, body),
                FinikSigner.privateKey(res("test-private.pem")));
        assertThat(ours).isEqualTo(res("payment.sig").trim());
    }

    static String paymentBodyForTest() throws Exception {
        var m = FinikService.class.getDeclaredMethod("paymentBody", String.class, String.class, String.class, BigDecimal.class, String.class, String.class);
        m.setAccessible(true);
        return (String) m.invoke(null, "acc-1", "NXTLVL APP", "PID", new BigDecimal("1500.50"),
                "https://x.example/student/payments/PID", "https://x.example/finik/webhook");
    }

    @Test
    void webhookSignedByFinikVerifies() throws Exception {
        Map<String, String> h = new TreeMap<>(Map.of("x-api-key", "k123", "x-api-timestamp", "1766300000000"));
        String body = res("webhook.json");
        assertThat(finik.verifyWebhook("POST", "/finik/webhook", List.of("wrong.example", "nxtlvl.example"), h, body, res("webhook.sig"))).isTrue();
        assertThat(finik.verifyWebhook("POST", "/finik/webhook", List.of("nxtlvl.example"), h, body.replace("1500", "15"), res("webhook.sig"))).isFalse();
    }

    @Test
    void catalogAndPaidWebhookUnlockTheCourse() throws Exception {
        // A course of its own, so other tests changing the demo courses can't interfere.
        Course spring = new Course();
        spring.setTitle("Spring Boot in Practice · online");
        spring.setOnlinePrice(new BigDecimal("39000"));
        spring = courses.save(spring);
        AppUser chen = users.findByEmailIgnoreCase("chen@student.local").orElseThrow();
        assertThat(enrollments.findByStudentIdAndCourseId(chen.getId(), spring.getId())).isEmpty();

        mvc.perform(get("/student/catalog").with(CHEN)).andExpect(status().isOk())
                .andExpect(content().string(containsString("Spring Boot in Practice · online")))
                .andExpect(content().string(containsString("39 000 som")))
                .andExpect(content().string(containsString("Pay with Finik QR")));

        // A payment as the checkout makes it (the call to Finik itself isn't made in tests).
        OnlinePayment op = new OnlinePayment();
        op.setId("11111111-2222-3333-4444-555555555555");
        op.setStudent(chen);
        op.setCourse(spring);
        op.setAmount(spring.getOnlinePrice());
        op.setPaymentUrl("https://pay.example/qr");
        online.save(op);
        mvc.perform(get("/student/payments/{id}", op.getId()).with(CHEN)).andExpect(status().isOk())
                .andExpect(content().string(containsString("waiting for Finik")));

        String body = "{\"id\":\"op-1_DEBIT\",\"transactionId\":\"tx-777\",\"status\":\"SUCCEEDED\",\"amount\":39000,"
                + "\"fields\":{\"paymentId\":\"" + op.getId() + "\",\"amount\":39000},\"requestDate\":1,\"transactionDate\":2}";

        // Unsigned or wrongly signed: refused, nothing unlocked.
        mvc.perform(webhook(body, "AAAA", System.currentTimeMillis())).andExpect(status().isUnauthorized());
        // Old timestamp: refused even with a good signature.
        long old = System.currentTimeMillis() - 10 * 60 * 1000;
        mvc.perform(webhook(body, sign(body, old), old)).andExpect(status().isUnauthorized());
        assertThat(enrollments.findByStudentIdAndCourseId(chen.getId(), spring.getId())).isEmpty();

        long now = System.currentTimeMillis();
        mvc.perform(webhook(body, sign(body, now), now)).andExpect(status().isOk());
        assertThat(enrollments.findByStudentIdAndCourseId(chen.getId(), spring.getId())).isPresent();
        OnlinePayment paid = online.findById(op.getId()).orElseThrow();
        assertThat(paid.getStatus()).isEqualTo(OnlinePaymentStatus.PAID);
        Payment crm = paid.getPayment();
        assertThat(crm.getStatus()).isEqualTo(PaymentStatus.PAID);
        assertThat(crm.getCurrency()).isEqualTo("KGS");
        assertThat(crm.getMethod()).isEqualTo("Finik QR");
        assertThat(crm.getReference()).isEqualTo("tx-777");

        // Finik retries: the second delivery changes nothing.
        long count = payments.count();
        now = System.currentTimeMillis();
        mvc.perform(webhook(body, sign(body, now), now)).andExpect(status().isOk());
        assertThat(payments.count()).isEqualTo(count);

        mvc.perform(get("/student/payments/{id}", op.getId()).with(CHEN)).andExpect(content().string(containsString("Payment received")));
        mvc.perform(get("/student/catalog").with(CHEN)).andExpect(content().string(containsString("You have access")));
        mvc.perform(get("/student/courses/{id}", spring.getId()).with(CHEN)).andExpect(status().isOk());
        // Other students can't see someone else's payment.
        mvc.perform(get("/student/payments/{id}", op.getId()).with(user("alice@student.local").roles("STUDENT")))
                .andExpect(status().isNotFound());
    }

    @Test
    void underpaymentDoesNotUnlock() throws Exception {
        Course sql = new Course();
        sql.setTitle("SQL online");
        sql.setOnlinePrice(new BigDecimal("17500"));
        sql = courses.save(sql);
        AppUser alice = users.findByEmailIgnoreCase("alice@student.local").orElseThrow();
        OnlinePayment op = new OnlinePayment();
        op.setId("99999999-2222-3333-4444-555555555555");
        op.setStudent(alice);
        op.setCourse(sql);
        op.setAmount(sql.getOnlinePrice());
        online.save(op);
        String body = "{\"transactionId\":\"tx-cheap\",\"status\":\"SUCCEEDED\",\"amount\":10,\"fields\":{\"paymentId\":\"" + op.getId() + "\"}}";
        long now = System.currentTimeMillis();
        mvc.perform(webhook(body, sign(body, now), now)).andExpect(status().isOk());
        assertThat(online.findById(op.getId()).orElseThrow().getStatus()).isEqualTo(OnlinePaymentStatus.STARTED);
        assertThat(enrollments.findByStudentIdAndCourseId(alice.getId(), sql.getId())).isEmpty();
    }

    @Test
    void adminSetsTheOnlinePrice() throws Exception {
        Course java = course("Java Fundamentals");
        mvc.perform(get("/admin/courses/{id}/edit", java.getId()).with(ADMIN)).andExpect(status().isOk())
                .andExpect(content().string(containsString("Online price in som")));
        mvc.perform(post("/admin/courses/save").with(csrf()).with(ADMIN).param("id", java.getId().toString())
                .param("title", java.getTitle()).param("price", "299").param("onlinePrice", "").param("published", "true"))
                .andExpect(status().is3xxRedirection());
        assertThat(course("Java Fundamentals").isForSale()).isFalse();
        mvc.perform(post("/admin/courses/save").with(csrf()).with(ADMIN).param("id", java.getId().toString())
                .param("title", java.getTitle()).param("price", "299").param("onlinePrice", "26000").param("published", "true"))
                .andExpect(status().is3xxRedirection());
        assertThat(course("Java Fundamentals").isForSale()).isTrue();
    }

    /** Signs as Finik would: the webhook reaches this app at host "localhost" in tests. */
    static String sign(String body, long ts) throws Exception {
        String sorted = sortedForTest(body);
        Map<String, String> h = new TreeMap<>(Map.of("x-api-timestamp", String.valueOf(ts)));
        return FinikSigner.sign(FinikSigner.canonical("POST", "/finik/webhook", "localhost", h, sorted),
                FinikSigner.privateKey(res("test-private.pem")));
    }

    static String sortedForTest(String body) throws Exception {
        var sort = FinikService.class.getDeclaredMethod("sortTopLevel", Map.class);
        sort.setAccessible(true);
        var json = tools.jackson.databind.json.JsonMapper.builder().build();
        return json.writeValueAsString(sort.invoke(null, FinikService.parse(body)));
    }

    static org.springframework.test.web.servlet.RequestBuilder webhook(String body, String signature, long ts) {
        return post("/finik/webhook").contentType("application/json").content(body)
                .header("signature", signature).header("x-api-timestamp", String.valueOf(ts));
    }
}
