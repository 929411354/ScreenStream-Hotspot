package com.connect_screen.mirror;

import android.util.Log;

import com.sun.net.httpserver.HttpServer;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;

/**
 * HTTP server running on port 47990, serving a bootstrap HTML page
 * for web-based viewers to connect to the screen mirroring session.
 */
public class WebViewerServer {

    private static final String TAG = "WebViewerServer";
    private static final int PORT = 47990;

    private HttpServer server;
    private String currentIp = "0.0.0.0";

    /**
     * Start the HTTP server on port 47990.
     */
    public void start() {
        try {
            server = HttpServer.create(new InetSocketAddress(PORT), 0);
            server.createContext("/", new BootstrapHandler());
            server.setExecutor(null); // use default executor
            server.start();
            Log.i(TAG, "WebViewerServer started on port " + PORT);
        } catch (IOException e) {
            Log.e(TAG, "Failed to start WebViewerServer", e);
        }
    }

    /**
     * Stop the HTTP server.
     */
    public void stop() {
        if (server != null) {
            server.stop(0);
            server = null;
            Log.i(TAG, "WebViewerServer stopped");
        }
    }

    /**
     * Update the IP address used in the bootstrap page.
     */
    public void updateAddress(String ip) {
        this.currentIp = (ip != null) ? ip : "0.0.0.0";
        Log.i(TAG, "WebViewerServer address updated to: " + currentIp);
    }

    /**
     * Handler that serves the bootstrap HTML page.
     */
    private class BootstrapHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            String html = buildBootstrapHtml();
            byte[] responseBytes = html.getBytes(StandardCharsets.UTF_8);

            exchange.getResponseHeaders().set("Content-Type", "text/html; charset=UTF-8");
            exchange.sendResponseHeaders(200, responseBytes.length);

            try (OutputStream os = exchange.getResponseBody()) {
                os.write(responseBytes);
            }
        }
    }

    /**
     * Build the bootstrap HTML page that connects viewers to the
     * Sunshine streaming server.
     */
    private String buildBootstrapHtml() {
        return "<!DOCTYPE html>\n" +
                "<html lang=\"zh-CN\">\n" +
                "<head>\n" +
                "    <meta charset=\"UTF-8\">\n" +
                "    <meta name=\"viewport\" content=\"width=device-width, initial-scale=1.0\">\n" +
                "    <title>ScreenStream - Hotspot</title>\n" +
                "    <style>\n" +
                "        * { margin: 0; padding: 0; box-sizing: border-box; }\n" +
                "        body {\n" +
                "            font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, sans-serif;\n" +
                "            background: #1a1a2e;\n" +
                "            color: #eee;\n" +
                "            display: flex;\n" +
                "            justify-content: center;\n" +
                "            align-items: center;\n" +
                "            min-height: 100vh;\n" +
                "        }\n" +
                "        .container {\n" +
                "            text-align: center;\n" +
                "            padding: 40px;\n" +
                "            background: #16213e;\n" +
                "            border-radius: 16px;\n" +
                "            box-shadow: 0 8px 32px rgba(0, 0, 0, 0.4);\n" +
                "            max-width: 480px;\n" +
                "            width: 90%;\n" +
                "        }\n" +
                "        h1 {\n" +
                "            font-size: 24px;\n" +
                "            margin-bottom: 16px;\n" +
                "            color: #e94560;\n" +
                "        }\n" +
                "        .ip-display {\n" +
                "            font-size: 36px;\n" +
                "            font-weight: bold;\n" +
                "            color: #0f3460;\n" +
                "            background: #e94560;\n" +
                "            padding: 12px 24px;\n" +
                "            border-radius: 8px;\n" +
                "            display: inline-block;\n" +
                "            margin: 16px 0;\n" +
                "        }\n" +
                "        .info {\n" +
                "            font-size: 14px;\n" +
                "            color: #a0a0b0;\n" +
                "            margin-top: 16px;\n" +
                "            line-height: 1.6;\n" +
                "        }\n" +
                "        .status {\n" +
                "            display: inline-block;\n" +
                "            width: 10px;\n" +
                "            height: 10px;\n" +
                "            background: #00ff88;\n" +
                "            border-radius: 50%;\n" +
                "            margin-right: 8px;\n" +
                "            animation: pulse 2s infinite;\n" +
                "        }\n" +
                "        @keyframes pulse {\n" +
                "            0%, 100% { opacity: 1; }\n" +
                "            50% { opacity: 0.3; }\n" +
                "        }\n" +
                "    </style>\n" +
                "</head>\n" +
                "<body>\n" +
                "    <div class=\"container\">\n" +
                "        <h1><span class=\"status\"></span>ScreenStream Hotspot</h1>\n" +
                "        <div class=\"ip-display\">" + currentIp + "</div>\n" +
                "        <div class=\"info\">\n" +
                "            <p>Open Moonlight client and connect to this IP address.</p>\n" +
                "            <p>Port: 47989 (Sunshine)</p>\n" +
                "            <p>Web Viewer Port: 47990</p>\n" +
                "        </div>\n" +
                "    </div>\n" +
                "</body>\n" +
                "</html>";
    }
}
