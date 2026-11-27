package com.aftercare.aftercareapi.support;

import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Controller;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.ResponseBody;

/**
 * Test-only controller for standalone MockMvc (which only detects stereotype beans). The never-active profile keeps
 * component scanning in the integration tests from registering it, so it never appears in the access matrix.
 */
@Controller
@Profile("boom-test-only")
@RequestMapping("/boom")
public class BoomController {

    public static final String MARKER = "ZZ-MARKER TREM68541212 zz@example.com";

    @RequestMapping(value = "/plain", method = RequestMethod.GET)
    @ResponseBody
    public String plain() {
        throw new IllegalStateException(MARKER);
    }

    @RequestMapping(value = "/nested", method = RequestMethod.GET)
    @ResponseBody
    public String nested() {
        throw new IllegalStateException("outer", new IllegalArgumentException(MARKER));
    }

    @RequestMapping(value = "/q/{code}", method = RequestMethod.GET)
    @ResponseBody
    public String withCode(@PathVariable String code) {
        throw new IllegalStateException("bad " + code);
    }

    @RequestMapping(value = "/denied", method = RequestMethod.GET)
    @ResponseBody
    public String denied() {
        throw new AccessDeniedException(MARKER);
    }
}
