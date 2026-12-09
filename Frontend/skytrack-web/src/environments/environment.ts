// Toutes les requêtes passent par l'API Gateway.
export const environment = {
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
