'use strict';

const http = require('node:http');

const upstream = new URL(
    process.env.E2E_UPSTREAM_URL || 'http://dashboard:8080'
);

if (upstream.protocol !== 'http:') {
    throw new Error('Unsupported CI upstream protocol');
}

const server = http.createServer((request, response) => {
    const proxy = http.request({
        hostname: upstream.hostname,
        port: upstream.port || 80,
        path: request.url,
        method: request.method,
        headers: {
            ...request.headers,
            host: upstream.host
        },
        timeout: 30000
    }, upstreamResponse => {
        response.writeHead(
            upstreamResponse.statusCode || 502,
            upstreamResponse.headers
        );

        upstreamResponse.pipe(response);
    });

    proxy.on('timeout', () => {
        proxy.destroy(new Error('Upstream timeout'));
    });

    proxy.on('error', () => {
        if (!response.headersSent) {
            response.writeHead(502);
        }

        response.end('EuroFlow CI upstream unavailable');
    });

    request.on('aborted', () => proxy.destroy());

    request.pipe(proxy);
});

server.listen(4200, '127.0.0.1', () => {
    console.log('EuroFlow CI loopback proxy ready');
});

process.on('SIGTERM', () => server.close());
process.on('SIGINT', () => server.close());