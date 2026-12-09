// URLs relatives : proxy.conf.json redirige /api vers l'API Gateway (:8080) et /health/* vers chaque
// service, car la gateway, Forecast et Analytics n'ont pas de configuration CORS.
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
