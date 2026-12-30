"""User Service integration tests against the running local Compose stack."""

import argparse
import subprocess
import time
import uuid
from pathlib import Path
from urllib.parse import quote, urlencode

from security_smoke import GATEWAY, UI, api, claims, exchange, expect, token
from update_realm import ADMIN_REALM, BASE, read_env, send


COMPOSE = ['docker', 'compose', '--env-file', '.env.keycloak.local']
USERS = '/api/users'
ME = USERS + '/me'
EUREKA = 'http://localhost:8761/eureka/apps/USER-SERVICE'
HEALTH = ('gateway', 'eureka', 'location', 'forecast', 'alert', 'iot', 'analytics', 'event', 'users')
DOCS = ('location-service', 'forecast-service', 'alert-notification-service', 'iot-sensor-service',
        'analytics-preferences-service', 'event-service', 'user-service')


def compose(*args, **kwargs):
    return subprocess.run([*COMPOSE, *args], check=True, **kwargs)


def wait_for(description, check, seconds=100):
    until = time.monotonic() + seconds
    while time.monotonic() < until:
        result = check()
        if result:
            return result
        time.sleep(2)
    raise AssertionError(description)


def registry():
    status, body = exchange(EUREKA, headers={'Accept': 'application/json'})
    return body['application']['instance'] if status == 200 else []


def registered_instance(instance_id):
    status, body = exchange(EUREKA + '/' + quote(instance_id, safe=''),
                            headers={'Accept': 'application/json'})
    return body['instance'] if status == 200 else None


def direct(path, expected, bearer=None):
    result = compose('exec', '-T', 'api-gateway', 'curl', '-sS', '--max-time', '10',
                     '-o', '/dev/null', '-w', '%{http_code}', '--header', '@-',
                     'http://user-service:8080' + path, capture_output=True,
                     input=(f'Authorization: Bearer {bearer}\n' if bearer else '').encode())
    expect(int(result.stdout), expected, f'Direct User Service {path}')


def own_profile(bearer, admin, first_name):
    identity = claims(bearer)
    status, profile = exchange(UI + ME, headers={'Authorization': f'Bearer {bearer}'})
    if status == 200:
        return profile

    expect(status, 404, 'Unlinked account')
    assert identity['email_verified'] is True
    fields = {'username': identity['preferred_username'], 'email': identity['email'],
              'firstName': first_name, 'lastName': 'SkyTrack', 'active': True}
    existing = next((user for user in api(USERS, 200, token=admin)
                     if user['username'].lower() == fields['username'].lower()), None)
    reservation = existing or api(USERS, 201, token=admin, method='POST',
                                  body={**fields, 'keycloakSubject': 'untrusted-subject'})
    assert not reservation['linked']
    profile = api(ME, 200, token=bearer, method='PUT',
                  body={**fields, 'keycloakSubject': 'untrusted-subject', 'active': False})
    assert profile['id'] == reservation['id'] and profile['linked'] and profile['active']
    assert api(ME, 200, token=bearer) == profile
    return profile


def check_alert(admin, user, regular_profile, sample, label):
    cities = api('/api/cities', 200, token=admin)
    if cities:
        city_id = cities[0]['id']
    else:
        region = api('/api/regions', 201, token=admin, method='POST',
                     body={'name': label, 'country': 'Tunisia'})
        city = api('/api/cities', 201, token=admin, method='POST',
                   body={'name': label, 'regionId': region['id'], 'latitude': 36.8, 'longitude': 10.2})
        city_id = city['id']
    alert = {'cityId': city_id, 'type': label, 'severity': 'LOW'}
    api('/api/alerts', 403, token=user, method='POST', body=alert)
    api('/api/alerts', 404, token=admin, method='POST',
        body={**alert, 'userIds': [regular_profile['id'], 9_223_372_036_854_775_807]})
    api('/api/alerts', 409, token=admin, method='POST',
        body={**alert, 'userIds': [regular_profile['id'], sample['id']]})
    assert not any(item['type'] == label for item in api(f'/api/alerts?cityId={city_id}', 200, token=admin))
    saved = api('/api/alerts', 201, token=admin, method='POST',
                body={**alert, 'userIds': [regular_profile['id'], regular_profile['id']]})
    notifications = api(f"/api/alerts/{saved['id']}/notifications", 200, token=admin)
    assert [item['userId'] for item in notifications] == [regular_profile['id']]
    print('Alert Feign lookup, caller JWT, missing/inactive recipients, and pre-write validation passed.')
    return alert


def check_restart(admin, own, alert):
    previous = registered_instance(registry()[0]['instanceId'])
    compose('stop', 'user-service')
    try:
        wait_for('Eureka did not remove the stopped instance',
                 lambda: registered_instance(previous['instanceId']) is None)
        api('/api/alerts', 503, token=admin, method='POST',
            body={**alert, 'type': alert['type'] + '-outage', 'userIds': [own['id']]})
        assert not any(item['type'] == alert['type'] + '-outage'
                       for item in api('/api/alerts', 200, token=admin))
    finally:
        compose('up', '-d', '--no-deps', '--wait', 'user-service')
    wait_for('Eureka did not register the restarted instance', lambda: registry() and
             registry()[0]['leaseInfo']['registrationTimestamp'] > previous['leaseInfo']['registrationTimestamp'])
    wait_for('Gateway did not rediscover User Service', lambda: exchange(UI + '/health/users')[0] == 200)
    assert api(ME, 200, token=admin)['id'] == own['id']
    print('Graceful deregistration, live Alert 503, re-registration and persistence across restart passed.')


def check_permanent_deletion(local, admin, user):
    def keycloak_admin():
        return send('/realms/master/protocol/openid-connect/token', method='POST', form={
            'client_id': 'admin-cli', 'grant_type': 'password',
            'username': local['KEYCLOAK_ADMIN_USERNAME'], 'password': local['KEYCLOAK_ADMIN_PASSWORD'],
        })['access_token']

    own = own_profile(admin, admin, 'Admin')
    api(f"{USERS}/{own['id']}/permanent", 409, token=admin, method='DELETE')
    cities = api('/api/cities', 200, token=admin)
    users = ADMIN_REALM + '/users'
    for scenario in ('existing', 'orphan', 'administrator'):
        label = f'deletion-{scenario}-{uuid.uuid4().hex[:10]}'
        password = 'Smoke!9-' + uuid.uuid4().hex
        master = keycloak_admin()
        send(users, token=master, method='POST', payload={
            'username': label, 'email': label + '@example.invalid', 'emailVerified': True,
            'firstName': 'Synthetic', 'lastName': 'Deletion', 'enabled': True,
            'credentials': [{'type': 'password', 'value': password, 'temporary': False}],
        })
        subject = send(users + '?' + urlencode({'username': label, 'exact': 'true'}), token=master)[0]['id']
        account = users + '/' + quote(subject, safe='')
        preferences = '/api/preferences/' + quote(subject, safe='')
        alert_path = None
        profile_path = None
        try:
            bearer = token('analytics-preferences-service', local['SKYTRACK_ANALYTICS_CLIENT_SECRET'], {
                'grant_type': 'password', 'username': label, 'password': password,
            })
            profile = api(ME, 200, token=bearer)
            assert profile['linked'] and profile['active']
            profile_path = f"{USERS}/{profile['id']}"
            permanent = profile_path + '/permanent'
            api(permanent, 401, method='DELETE')
            api(permanent, 403, token=user, method='DELETE')
            api('/api/preferences/me', 201, token=bearer, method='POST', body={
                'temperatureUnit': 'CELSIUS', 'language': 'en', 'alertsEnabled': True,
            })
            if cities:
                alert = api('/api/alerts', 201, token=admin, method='POST', body={
                    'cityId': cities[0]['id'], 'type': label, 'severity': 'LOW',
                    'userIds': [profile['id'], own['id']],
                })
                alert_path = f"/api/alerts/{alert['id']}"

            if scenario == 'administrator':
                clients = ADMIN_REALM + '/clients'
                query = urlencode({'clientId': 'analytics-preferences-service'})
                client = send(f'{clients}?{query}', token=master)[0]['id']
                role = send(f'{clients}/{client}/roles/admin', token=master)
                send(f'{account}/role-mappings/clients/{client}', token=master, method='POST', payload=[role])
                api(permanent, 409, token=admin, method='DELETE')
                api(profile_path, 200, token=admin)
                api(preferences, 200, token=admin)
                assert send(account, token=master)['id'] == subject
            elif scenario == 'orphan':
                send(account, token=master, method='DELETE')
                expect(exchange(BASE + account, headers={'Authorization': f'Bearer {master}'})[0], 404, scenario)
            else:
                assert send(account, token=master)['id'] == subject

            if scenario == 'administrator':
                send(account, token=master, method='DELETE')
            api(permanent, 204, token=admin, method='DELETE')
            expect(exchange(BASE + account, headers={'Authorization': f'Bearer {master}'})[0], 404, scenario)
            api(profile_path, 404, token=admin)
            api(preferences, 404, token=admin)
            api(ME, 403, token=bearer)
            if alert_path:
                remaining = api(alert_path + '/notifications', 200, token=admin)
                assert [entry['userId'] for entry in remaining] == [own['id']]
            print(f'Permanent deletion check passed for {scenario}.', flush=True)
        finally:
            master = keycloak_admin()
            exchange(BASE + account, method='DELETE', headers={'Authorization': f'Bearer {master}'})
            if profile_path:
                exchange(UI + profile_path + '/permanent', method='DELETE',
                         headers={'Authorization': f'Bearer {admin}'})
            if alert_path:
                api(alert_path, 204, token=admin, method='DELETE')
            exchange(UI + preferences, method='DELETE', headers={'Authorization': f'Bearer {admin}'})


def main(restart, deletion_only):
    local = read_env(Path('.env.keycloak.local'))
    client = 'analytics-preferences-service'
    admin, user = (token(client, local['SKYTRACK_ANALYTICS_CLIENT_SECRET'], {
        'grant_type': 'password', 'username': f'skytrack-{role}',
        'password': local[f'SKYTRACK_DEMO_{role.upper()}_PASSWORD'],
    }) for role in ('admin', 'user'))
    if deletion_only:
        check_permanent_deletion(local, admin, user)
        return
    machine = token('api-gateway', local['SKYTRACK_GATEWAY_CLIENT_SECRET'], {'grant_type': 'client_credentials'})

    for service in HEALTH:
        assert api(f'/health/{service}', 200)['status'] == 'UP'
    status, config = exchange(GATEWAY + '/v3/api-docs/swagger-config')
    expect(status, 200, 'Swagger configuration')
    assert len(config['urls']) == len(DOCS)
    for service in DOCS:
        status, schema = exchange(GATEWAY + f'/{service}/v3/api-docs')
        expect(status, 200, f'{service} OpenAPI')
        assert 'paths' in schema
        if service == 'user-service':
            assert '/api/users/me' in schema['paths']
    print('All nine Gateway health routes and seven aggregated OpenAPI documents passed.')

    instances = registry()
    assert len(instances) == 1 and instances[0]['status'] == 'UP'
    assert instances[0]['healthCheckUrl'] == 'http://user-service:8080/actuator/health'
    instance_id = instances[0]['instanceId']
    latest = registered_instance(instance_id)['leaseInfo']['lastRenewalTimestamp']
    wait_for('Eureka heartbeat did not advance',
             lambda: registered_instance(instance_id)['leaseInfo']['lastRenewalTimestamp'] > latest, 50)
    print('Eureka registration and advancing heartbeat passed.')

    api(USERS, 401)
    api(ME, 401, token='invalid-token')
    direct(USERS, 401)
    direct(ME, 401, 'invalid-token')
    direct(USERS, 403, machine)
    direct(USERS, 403, user)
    direct(USERS, 200, admin)
    api(USERS, 403, token=user)
    api(ME, 403, token=machine)

    own = own_profile(admin, admin, 'Admin')
    regular = own_profile(user, admin, 'Utilisateur')
    assert own['id'] != regular['id']
    api(f"{USERS}/{own['id']}", 403, token=user)
    api(USERS, 403, token=user, method='POST', body={})
    api(f"{USERS}/{own['id']}", 403, token=user, method='PUT', body={})
    assert api(ME, 200, token=user)['id'] == regular['id']
    assert api(ME, 200, token=user, method='PUT', body={
        'firstName': regular['firstName'], 'lastName': regular['lastName'],
        'id': own['id'], 'keycloakSubject': claims(admin)['sub'],
    })['id'] == regular['id']
    api(f'{USERS}/9223372036854775807', 404, token=admin)
    api(USERS, 400, token=admin, method='POST', body={'username': 'missing-fields'})

    label = 'user-smoke-' + uuid.uuid4().hex[:10]
    fields = {'username': label, 'email': label + '@example.invalid', 'active': True,
              'firstName': 'Synthetic', 'lastName': 'Test'}
    sample = api(USERS, 201, token=admin, method='POST', body=fields)
    path = f"{USERS}/{sample['id']}"
    try:
        assert api(path, 200, token=admin)['linked'] is False
        api(USERS, 409, token=admin, method='POST',
            body={**fields, 'username': fields['username'].upper(), 'email': label + '-other@example.invalid'})
        api(USERS, 409, token=admin, method='POST',
            body={**fields, 'username': label + '-other', 'email': fields['email'].upper()})
        assert api(path, 200, token=admin, method='PUT',
                   body={**fields, 'firstName': 'Edited', 'active': False})['active'] is False
        assert api(path, 200, token=admin, method='PUT', body=fields)['active'] is True
        api(path, 204, token=admin, method='DELETE')
        assert api(path, 200, token=admin)['active'] is False
        print('Independent JWT authorization, profile ownership, CRUD and PostgreSQL uniqueness passed.')
        alert = check_alert(admin, user, regular, sample, label)
        if restart:
            check_restart(admin, own, alert)
    finally:
        api(path, 204, token=admin, method='DELETE')


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--restart-user-service', action='store_true',
                        help='Briefly stop and restart User Service to check outage handling and persistence.')
    parser.add_argument('--deletion-only', action='store_true',
                        help='Run permanent deletion tests with disposable Keycloak users.')
    args = parser.parse_args()
    main(args.restart_user_service, args.deletion_only)
