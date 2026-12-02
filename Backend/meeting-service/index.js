const express = require('express');
const { Eureka } = require('eureka-js-client');
const pkg = require('./package.json');

// Port read from the PORT environment variable so several instances can run
const PORT = Number(process.env.PORT) || 8083;
const HOST = process.env.HOST_NAME || 'localhost';
const EUREKA_HOST = process.env.EUREKA_HOST || 'localhost';
const EUREKA_PORT = Number(process.env.EUREKA_PORT) || 8761;

const app = express();

app.get('/api/meetings/hello', (req, res) => {
  res.json({ message: `Hello from Meeting service (port ${PORT})` });
});

// Health endpoint declared to Eureka (healthCheckUrl)
app.get('/health', (req, res) => {
  res.status(200).json({ status: 'UP' });
});

// Info endpoint declared to Eureka (statusPageUrl), read from package.json
app.get('/info', (req, res) => {
  res.json({ app: { name: pkg.name, version: pkg.version, description: pkg.description } });
});

const baseUrl = `http://${HOST}:${PORT}`;

const eurekaClient = new Eureka({
  instance: {
    app: 'MEETING',
    instanceId: `${HOST}:meeting:${PORT}`,
    hostName: HOST,
    ipAddr: '127.0.0.1',
    port: { $: PORT, '@enabled': true },
    vipAddress: 'meeting',
    homePageUrl: `${baseUrl}/`,
    statusPageUrl: `${baseUrl}/info`,
    healthCheckUrl: `${baseUrl}/health`,
    dataCenterInfo: {
      '@class': 'com.netflix.appinfo.InstanceInfo$DefaultDataCenterInfo',
      name: 'MyOwn',
    },
  },
  eureka: {
    host: EUREKA_HOST,
    port: EUREKA_PORT,
    servicePath: '/eureka/apps/',
    maxRetries: 10,
    requestRetryDelay: 3000,
  },
});

const server = app.listen(PORT, () => {
  console.log(`Meeting service listening on port ${PORT}`);
  eurekaClient.start((error) => {
    if (error) console.error('Eureka registration failed:', error.message);
    else console.log('Registered in Eureka as MEETING');
  });
});

// Unregister from Eureka on shutdown
function shutdown() {
  eurekaClient.stop(() => server.close(() => process.exit(0)));
}
process.on('SIGINT', shutdown);
process.on('SIGTERM', shutdown);
