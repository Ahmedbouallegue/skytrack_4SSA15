"""Exercise the secured local Compose APIs without printing credentials or tokens."""

import base64
import json
import subprocess
import sys
import time
import uuid
from pathlib import Path
from urllib.error import HTTPError
from urllib.parse import urlencode
from urllib.request import ProxyHandler, Request, build_opener

from update_realm import read_env


UI = 'http://localhost:4200'
GATEWAY = 'http://localhost:8080'
ISSUER = 'http://localhost:8089/realms/skytrack'
OPENER = build_opener(ProxyHandler({}))


def exchange(url, *, method='GET', data=None, headers=None):
    request = Request(url, method=method, data=data, headers=headers or {})
    try:
        with OPENER.open(request, timeout=15) as response:
            content = response.read()
            if content and 'json' in response.headers.get('Content-Type', ''):
                content = json.loads(content)
            return response.status, content
    except HTTPError as error:
        return error.code, None


def expect(actual, expected, label):
    if actual != expected:
        raise AssertionError(f'{label}: expected HTTP {expected}, got {actual}')


def api(path, expected, *, token=None, method='GET', body=None):
    headers = {'Authorization': f'Bearer {token}'} if token else {}
    data = None
    if body is not None:
        headers['Content-Type'] = 'application/json'
        data = json.dumps(body).encode()
    status, result = exchange(UI + path, method=method, data=data, headers=headers)
    expect(status, expected, f'{method} {path}')
    return result


def claims(token):
    payload = token.split('.')[1]
    return json.loads(base64.urlsafe_b64decode(payload + '=' * (-len(payload) % 4)))


def token(client, secret, form):
    basic = base64.b64encode(f'{client}:{secret}'.encode()).decode()
    status, result = exchange(ISSUER + '/protocol/openid-connect/token', method='POST',
                              data=urlencode(form).encode(), headers={
                                  'Authorization': f'Basic {basic}',
                                  'Content-Type': 'application/x-www-form-urlencoded',
                              })
    expect(status, 200, f'Keycloak token for {client}')
    value = result['access_token']
    payload = claims(value)
    audience = payload['aud'] if isinstance(payload['aud'], list) else [payload['aud']]
    assert payload['iss'] == ISSUER and 'skytrack-api' in audience, 'Wrong issuer or audience'
    return value


def check_preferences(admin, user):
    path = '/api/preferences/me'
    subject = claims(user)['sub']
    stranger = 'security-smoke-' + uuid.uuid4().hex
    api('/api/preferences', 403, token=user)
    api(f'/api/preferences/{stranger}', 403, token=user)
    api('/api/preferences', 200, token=admin)
    headers = {'Authorization': f'Bearer {user}'}
    status, current = exchange(UI + path, headers=headers)
    if status == 200:
        assert current['userId'] == subject, 'Unexpected preference owner'
        print('Preference owner verified. Existing own preference kept intact.')
        return
    expect(status, 404, 'GET own preferences before creation')
    fields = {'temperatureUnit': 'CELSIUS', 'language': 'fr', 'alertsEnabled': True}
    own = api(path, 201, token=user, method='POST', body=fields)
    try:
        assert own['userId'] == subject, 'Creation did not assign JWT subject'
        status, updated = exchange(UI + path, method='PUT', headers={**headers, 'Content-Type': 'application/json'},
                                   data=json.dumps({**fields, 'language': 'en', 'userId': stranger}).encode())
        assert status in (200, 400), 'Ownership assertion was not safely handled'
        if status == 200:
            assert updated['userId'] == subject and updated['language'] == 'en'
        api(f'/api/preferences/{stranger}', 404, token=admin)
    finally:
        api(path, 204, token=user, method='DELETE')
    print('Own preference create, scope check and cleanup passed.')


def check_crud(admin, user):
    name = 'Security smoke ' + uuid.uuid4().hex[:8]
    fields = {'name': name, 'country': 'Tunisia'}
    api('/api/regions', 403, token=user, method='POST', body=fields)
    region = api('/api/regions', 201, token=admin, method='POST', body=fields)
    region_path = f"/api/regions/{region['id']}"
    try:
        api(region_path, 200, token=user)
        api(region_path, 200, token=admin, method='PUT', body={**fields, 'name': name + ' Updated'})
        city = api('/api/cities', 201, token=admin, method='POST', body={
            'name': name, 'regionId': region['id'], 'latitude': 36.8, 'longitude': 10.2,
        })
        try:
            alert = api('/api/alerts', 201, token=admin, method='POST', body={
                'cityId': city['id'], 'type': name, 'severity': 'LOW',
            })
            try:
                api(f"/api/alerts/{alert['id']}", 200, token=user)
                api(f"/api/alerts/{alert['id']}/details", 403, token=user)
            finally:
                api(f"/api/alerts/{alert['id']}", 204, token=admin, method='DELETE')
        finally:
            api(f"/api/cities/{city['id']}", 204, token=admin, method='DELETE')
    finally:
        api(region_path, 204, token=admin, method='DELETE')
    print('Admin Location CRUD and bearer propagation from Alert to Location passed.')


def check_rabbit(admin):
    station = 'security-smoke-' + uuid.uuid4().hex[:8]
    api('/api/stations', 201, token=admin, method='POST', body={'id': station, 'name': 'Security smoke test'})
    api(f'/api/stations/{station}/measurements', 201, token=admin, method='POST', body={
        'temperature': 21.5, 'humidity': 60, 'rainfall': 0,
    })
    for _ in range(10):
        status, ingestion = exchange(f'{UI}/api/analytics/stations/{station}/ingestion',
                                     headers={'Authorization': f'Bearer {admin}'})
        if status == 200 and ingestion['processedMeasurements'] == 1:
            print('Analytics persisted the IoT measurement receipt. The synthetic station remains because the API has no station delete endpoint.')
            return
        time.sleep(2)
    raise AssertionError('Analytics did not persist the matching IoT measurement receipt')


def check_direct(user):
    paths = {
        'location-service:8081': 'cities', 'forecast-service:8082': 'forecasts',
        'alert-notification-service:8083': 'alerts', 'iot-sensor-service:8084': 'stations',
        'analytics-preferences-service:8085': 'preferences/me', 'event-service:8088': 'events/hello',
    }
    for host, path in paths.items():
        result = subprocess.check_output(['docker', 'compose', '--env-file', '.env.keycloak.local', 'exec', '-T',
                                          'api-gateway', 'curl', '-sS', '--max-time', '5', '-o', '/dev/null', '-w', '%{http_code}',
                                          f'http://{host}/api/{path}'])
        expect(int(result), 401, f'Direct unauthenticated request to {host}')
    result = subprocess.check_output(['docker', 'compose', '--env-file', '.env.keycloak.local', 'exec', '-T',
                                      'api-gateway', 'curl', '-sS', '--max-time', '5', '-o', '/dev/null', '-w', '%{http_code}',
                                      '--header', '@-', 'http://analytics-preferences-service:8085/api/preferences'],
                                     input=f'Authorization: Bearer {user}\n'.encode())
    expect(int(result), 403, 'Direct authenticated non-admin preference collection request')
    print('All six services independently reject unauthenticated requests on the Docker network.')


def check_management(admin, user):
    for client, status in ((None, 401), (user, 403), (admin, 200)):
        headers = {'Authorization': f'Bearer {client}'} if client else {}
        result, _ = exchange(GATEWAY + '/actuator/gateway/routes', headers=headers)
        expect(result, status, 'Gateway route actuator authorization')
    for service in ('location-service', 'alert-notification-service'):
        status, schema = exchange(f'{GATEWAY}/{service}/v3/api-docs')
        expect(status, 200, f'{service} aggregated schema')
        assert schema['servers'][0]['url'] == '/', f'{service} schema must use Gateway root'
        assert schema['components']['securitySchemes']['bearerAuth']['scheme'] == 'bearer'
    print('Public Swagger aggregation and admin-only route inspection passed.')


def main(include_rabbit):
    values = read_env(Path('.env.keycloak.local'))
    analytics = 'analytics-preferences-service'
    machine = token('api-gateway', values['SKYTRACK_GATEWAY_CLIENT_SECRET'], {'grant_type': 'client_credentials'})
    admin, user = (token(analytics, values['SKYTRACK_ANALYTICS_CLIENT_SECRET'], {
        'grant_type': 'password', 'username': f'skytrack-{role}',
        'password': values[f'SKYTRACK_DEMO_{role.upper()}_PASSWORD'],
    }) for role in ('admin', 'user'))
    for service in ('gateway', 'location', 'forecast', 'alert', 'iot', 'analytics', 'event', 'eureka'):
        assert api(f'/health/{service}', 200)['status'] == 'UP', f'{service} is not UP'
    for path in ('/api/cities', '/api/forecasts', '/api/alerts', '/api/stations', '/api/preferences/me', '/api/events/hello'):
        api(path, 401)
        api(path, 401, token='invalid')
    for path in ('/api/regions', '/api/cities', '/api/forecasts', '/api/alerts', '/api/stations', '/api/events/hello'):
        api(path, 200, token=user)
    api('/api/cities', 200, token=machine)
    api('/api/preferences', 403, token=machine)
    api('/api/events/hello', 403, token=machine)
    api('/api/notifications', 403, token=user)
    api('/api/notifications', 200, token=admin)
    print('Eight health routes, JWT enforcement on six services and scoped machine access passed.')
    check_direct(user)
    check_management(admin, user)
    check_preferences(admin, user)
    check_crud(admin, user)
    if include_rabbit:
        check_rabbit(admin)


if __name__ == '__main__':
    try:
        main('--rabbit' in sys.argv[1:])
    except AssertionError as error:
        sys.exit(str(error))
    except Exception as error:
        sys.exit(f'Security smoke stopped ({type(error).__name__}). Verify the local stack and credentials.')
