package cn.net.susan.sra.web.filter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.ContentCachingRequestWrapper;
import org.springframework.web.util.ContentCachingResponseWrapper;

@Component
@Slf4j
/**
 * Web 过滤器：ApiRequestResponseLogFilter
 */
public class ApiRequestResponseLogFilter extends OncePerRequestFilter {

    private static final int MAX_LOG_BODY_CHARS = 4096;

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String uri = request.getRequestURI();
        if (uri == null) {
            return true;
        }
        return !(uri.startsWith("/api/"));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        long startNs = System.nanoTime();
        ContentCachingRequestWrapper requestWrapper = new ContentCachingRequestWrapper(request);
        ContentCachingResponseWrapper responseWrapper = new ContentCachingResponseWrapper(response);
        try {
            filterChain.doFilter(requestWrapper, responseWrapper);
        } finally {
            long costMs = (System.nanoTime() - startNs) / 1_000_000;
            String method = requestWrapper.getMethod();
            String uri = requestWrapper.getRequestURI();
            String query = requestWrapper.getQueryString();
            String api = (query == null || query.isBlank()) ? uri : (uri + "?" + query);

            String requestBody = readRequestBody(requestWrapper);
            String responseBody = readResponseBody(responseWrapper);

            int status = responseWrapper.getStatus();
            log.info("api.access method={}, api={}, status={}, costMs={}, requestBody={}, responseBody={}",
                    method, api, status, costMs, requestBody, responseBody);
            responseWrapper.copyBodyToResponse();
        }
    }

    private String readRequestBody(ContentCachingRequestWrapper request) {
        if (!isReadableContentType(request.getContentType())) {
            return "";
        }
        if (isMultipart(request.getContentType())) {
            return "";
        }
        byte[] buf = request.getContentAsByteArray();
        if (buf == null || buf.length == 0) {
            return "";
        }
        Charset charset = resolveCharset(request.getContentType(), request.getCharacterEncoding());
        return abbreviate(new String(buf, charset));
    }

    private String readResponseBody(ContentCachingResponseWrapper response) {
        if (!isReadableContentType(response.getContentType())) {
            return "";
        }
        byte[] buf = response.getContentAsByteArray();
        if (buf == null || buf.length == 0) {
            return "";
        }
        Charset charset = resolveCharset(response.getContentType(), response.getCharacterEncoding());
        return abbreviate(new String(buf, charset));
    }

    private boolean isReadableContentType(String contentType) {
        if (!StringUtils.hasText(contentType)) {
            return true;
        }
        try {
            MediaType mt = MediaType.parseMediaType(contentType);
            if (MediaType.APPLICATION_JSON.includes(mt)) {
                return true;
            }
            if (MediaType.TEXT_PLAIN.includes(mt) || MediaType.TEXT_HTML.includes(mt) || MediaType.APPLICATION_XML.includes(mt)) {
                return true;
            }
            String subtype = mt.getSubtype();
            return subtype != null && subtype.toLowerCase().contains("json");
        } catch (Exception e) {
            return true;
        }
    }

    private boolean isMultipart(String contentType) {
        if (!StringUtils.hasText(contentType)) {
            return false;
        }
        return contentType.toLowerCase().startsWith(MediaType.MULTIPART_FORM_DATA_VALUE);
    }

    private Charset resolveCharset(String contentType, String encoding) {
        Charset charsetFromContentType = parseCharsetFromContentType(contentType);
        if (charsetFromContentType != null) {
            return charsetFromContentType;
        }
        if (isReadableContentType(contentType)) {
            return StandardCharsets.UTF_8;
        }
        if (!StringUtils.hasText(encoding)) {
            return StandardCharsets.UTF_8;
        }
        try {
            return Charset.forName(encoding);
        } catch (Exception e) {
            return StandardCharsets.UTF_8;
        }
    }

    private Charset parseCharsetFromContentType(String contentType) {
        if (!StringUtils.hasText(contentType)) {
            return null;
        }
        try {
            MediaType mt = MediaType.parseMediaType(contentType);
            return mt.getCharset();
        } catch (Exception e) {
            return null;
        }
    }

    private String abbreviate(String s) {
        if (s == null) {
            return "";
        }
        String normalized = s.replaceAll("\\s+", " ").trim();
        if (normalized.length() <= MAX_LOG_BODY_CHARS) {
            return normalized;
        }
        return normalized.substring(0, MAX_LOG_BODY_CHARS) + "...";
    }
}
