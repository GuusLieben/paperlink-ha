package org.paperlink.rcp;

import tools.jackson.databind.ObjectMapper;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.paperlink.rcp.service.Services;
import org.paperlink.rcp.protocol.Payloads;
import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.paperlink.rcp.ServiceTest.MAC;

class HttpTest {
    @TempDir Path temp;
    private final ObjectMapper json = new ObjectMapper();
    private final HttpClient client = HttpClient.newHttpClient();

    @Test void nativeAndLegacyApi() throws Exception {
        try (ConfigurableApplicationContext context = start("http.db")) {
            Services services = context.getBean(Services.class);
            var packet = ServiceTest.checkIn();
            services.repository().recordCheckIn(packet, 1234, Payloads.CheckIn.decode(packet.payload()));
            String base = base(context);
                assertEquals("disabled", json.readTree(get(base+"/api/status").body()).get("radio").asString());
                assertEquals(200, get(base+"/").statusCode());
                assertEquals(200, get(base+"/static/api.js").statusCode());
                assertEquals(200, get(base+"/openapi.json").statusCode());
                assertEquals(4, json.readTree(get(base+"/get_db").body()).get("tags").get(0).get("hwType").asInt());
                assertEquals("02:00:00:00:00:01", json.readTree(get(base+"/get_wifi_config").body()).get("mac").asString());
                assertEquals(296, json.readTree(get(base+"/tagtypes/04.json").body()).get("width").asInt());
                byte[] image = png();
                var upload = multipart(base+"/api/tags/"+MAC+"/image?color=true", "file", image);
                assertEquals(200, upload.statusCode(), upload.body());
                assertEquals(11248, json.readTree(upload.body()).get("bytes").asInt());
                assertEquals(200, get(base+"/api/tags/"+MAC+"/preview/pending").statusCode());
                var legacy = multipart(base+"/imgupload", "image", image);
                assertEquals(200, legacy.statusCode(), legacy.body());
                assertEquals("OK", legacy.body());
                assertEquals(404, get(base+"/current/"+MAC+".raw").statusCode());
                var response = client.send(HttpRequest.newBuilder(URI.create(base+"/api/tags/"+MAC+"/settings"))
                        .header("Content-Type","application/x-www-form-urlencoded")
                        .POST(HttpRequest.BodyPublishers.ofString("alias=Office&interval=3")).build(),HttpResponse.BodyHandlers.ofString());
                assertEquals(200, response.statusCode(), response.body());
                assertEquals("Office", json.readTree(response.body()).get("alias").asString());

                var events = new LinkedBlockingQueue<String>();
                var socket = client.newWebSocketBuilder().buildAsync(URI.create(base.replace("http:","ws:")+"/ws"),
                        new WebSocket.Listener() {
                            @Override public CompletionStage<?> onText(WebSocket ws, CharSequence data, boolean last) {
                                events.add(data.toString()); ws.request(1); return null;
                            }
                        }).get(5, TimeUnit.SECONDS);
                var event = events.poll(5,TimeUnit.SECONDS);
                assertNotNull(event);
                assertTrue(event.contains(MAC),event);
                assertTrue(event.contains("tags"),event);
                assertTrue(events.poll(5, TimeUnit.SECONDS).contains("sys"));
                socket.sendClose(WebSocket.NORMAL_CLOSURE,"done").get(5,TimeUnit.SECONDS);
        }
    }

    @Test void radioSettingsEndpointsAndRestart() throws Exception {
        try (var context = start("settings.db")) {
            String base = base(context);
            var settings = json.readTree(get(base + "/api/radio/settings").body());
            assertEquals("conbee-ii", settings.get("profile").asString());
            assertEquals(3, json.readTree(get(base + "/api/radio/profiles").body()).size());
            assertTrue(json.readTree(get(base + "/api/radio/devices").body()).isArray());
            assertTrue(get(base + "/").body().contains("radio-form"));
            assertEquals(200, get(base + "/static/radio-settings.js").statusCode());

            String update = """
                    {"profile":"sonoff-zbdongle-e","port":"/dev/test-existing","channel":20,
                     "baudrate":460800,"rtscts":false,"xonxoff":false,"enabled":false}
                    """;
            var saved = put(base + "/api/radio/settings", update);
            assertEquals(200, saved.statusCode(), saved.body());
            assertEquals("sonoff-zbdongle-e", json.readTree(saved.body()).get("profile").asString());
            assertEquals(20, json.readTree(get(base + "/get_ap_config").body()).get("channel").asInt());
            assertEquals(20, json.readTree(get(base + "/sysinfo").body()).get("channel").asInt());
            assertEquals(400, put(base + "/api/radio/settings", update.replace("test-existing", "not-detected")).statusCode());
            assertEquals(400, put(base + "/api/radio/settings", update.replace("460800", "0")).statusCode());
            assertEquals(400, put(base + "/api/radio/settings", "{\"profile\":\"conbee-ii\"}").statusCode());
            assertEquals(200, client.send(HttpRequest.newBuilder(URI.create(base + "/api/radio/reconnect"))
                    .POST(HttpRequest.BodyPublishers.noBody()).build(), HttpResponse.BodyHandlers.ofString()).statusCode());
        }
        try (var restarted = start("settings.db")) {
            var settings = json.readTree(get(base(restarted) + "/api/radio/settings").body());
            assertEquals("sonoff-zbdongle-e", settings.get("profile").asString());
            assertEquals("/dev/test-existing", settings.get("port").asString());
            assertEquals(20, settings.get("channel").asInt());
        }
    }

    @Test void managedSettingsOverrideSavedSettingsWithoutDestroyingThem() throws Exception {
        String update = """
                {"profile":"sonoff-zbdongle-e","port":"/dev/test-existing","channel":20,
                 "baudrate":460800,"rtscts":false,"xonxoff":false,"enabled":false}
                """;
        try (var context = start("managed.db")) {
            assertEquals(200, put(base(context) + "/api/radio/settings", update).statusCode());
        }
        try (var context = new SpringApplicationBuilder(PaperLink.class).run(
                "--OEPL_DB=" + temp.resolve("managed.db"), "--OEPL_RADIO_ENABLED=false",
                "--OEPL_RADIO_SETTINGS_MANAGED=true", "--OEPL_CHANNEL=26",
                "--server.address=127.0.0.1", "--server.port=0")) {
            String base = base(context);
            var settings = json.readTree(get(base + "/api/radio/settings").body());
            assertEquals("conbee-ii", settings.get("profile").asString());
            assertEquals(26, settings.get("channel").asInt());
            assertTrue(json.readTree(get(base + "/api/status").body()).get("radio_settings_managed").asBoolean());
            assertEquals(409, put(base + "/api/radio/settings", update).statusCode());
            assertEquals(26, json.readTree(get(base + "/api/radio/settings").body()).get("channel").asInt());
        }
        try (var context = start("managed.db")) {
            var settings = json.readTree(get(base(context) + "/api/radio/settings").body());
            assertEquals("sonoff-zbdongle-e", settings.get("profile").asString());
            assertEquals(20, settings.get("channel").asInt());
            assertFalse(json.readTree(get(base(context) + "/api/status").body()).get("radio_settings_managed").asBoolean());
        }
    }

    @Test void dashboardUsesIngressRelativeUrls() throws Exception {
        try (var context = start("ingress.db")) {
            String base = base(context);
            String html = get(base + "/").body();
            assertTrue(html.contains("src=\"./static/dashboard.js\""));
            assertTrue(html.contains("href=\"./static/style.css\""));
            assertFalse(get(base + "/static/api.js").body().contains("request(\"/api/"));
            assertTrue(get(base + "/docs").body().contains("href=\"./openapi.json\""));
        }
    }

    private ConfigurableApplicationContext start(String database) {
        return new SpringApplicationBuilder(PaperLink.class).run(
                "--OEPL_DB=" + temp.resolve(database), "--OEPL_RADIO_ENABLED=false",
                "--OEPL_PORT=/dev/test-existing", "--server.address=127.0.0.1", "--server.port=0");
    }

    private static String base(ConfigurableApplicationContext context) {
        return "http://127.0.0.1:" + context.getEnvironment().getProperty("local.server.port");
    }

    private HttpResponse<String> put(String uri, String value) throws Exception {
        return client.send(HttpRequest.newBuilder(URI.create(uri)).header("Content-Type", "application/json")
                .PUT(HttpRequest.BodyPublishers.ofString(value)).build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> get(String uri) throws Exception {
        return client.send(HttpRequest.newBuilder(URI.create(uri)).GET().build(),HttpResponse.BodyHandlers.ofString());
    }

    private static byte[] png() throws Exception {
        var out = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(296,152,BufferedImage.TYPE_INT_RGB),"png",out);
        return out.toByteArray();
    }

    private HttpResponse<String> multipart(String uri, String field, byte[] image) throws Exception {
        String boundary = "PaperLinkBoundary";
        var body = new ByteArrayOutputStream();
        body.write(("--"+boundary+"\r\nContent-Disposition: form-data; name=\"mac\"\r\n\r\n"+MAC+"\r\n"
                +"--"+boundary+"\r\nContent-Disposition: form-data; name=\""+field+"\"; filename=\"test.png\"\r\nContent-Type: image/png\r\n\r\n").getBytes(StandardCharsets.UTF_8));
        body.write(image);
        body.write(("\r\n--"+boundary+"--\r\n").getBytes(StandardCharsets.UTF_8));
        return client.send(HttpRequest.newBuilder(URI.create(uri))
                .header("Content-Type","multipart/form-data; boundary="+boundary)
                .POST(HttpRequest.BodyPublishers.ofByteArray(body.toByteArray())).build(),HttpResponse.BodyHandlers.ofString());
    }
}
