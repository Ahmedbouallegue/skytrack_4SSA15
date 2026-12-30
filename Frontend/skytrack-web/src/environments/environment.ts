// Toutes les requêtes passent par l'API Gateway.
export const environment = {
  keycloak: { url: 'http://localhost:8089', realm: 'skytrack', clientId: 'skytrack-web' },
  api: {
    location: '/api',
    forecast: '/api',
    alert: '/api',
    iot: '/api',
    analytics: '/api',
    event: '/api',
  },
  health: '/health',
};
