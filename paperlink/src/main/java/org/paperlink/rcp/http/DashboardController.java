package org.paperlink.rcp.http;

import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class DashboardController {
    @GetMapping(path = "/", produces = MediaType.TEXT_HTML_VALUE)
    public Resource index() { return new ClassPathResource("web/index.html"); }

    @GetMapping(path = "/docs", produces = MediaType.TEXT_HTML_VALUE)
    public Resource docs() { return new ClassPathResource("web/docs.html"); }

    @GetMapping(path = "/openapi.json", produces = MediaType.APPLICATION_JSON_VALUE)
    public Resource openApi() { return new ClassPathResource("openapi.json"); }
}
