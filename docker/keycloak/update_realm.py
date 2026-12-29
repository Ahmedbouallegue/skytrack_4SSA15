"""Apply SkyTrack audience mappers to an existing local realm without reimporting it."""

import argparse
import json
import sys
from pathlib import Path
from urllib.error import HTTPError, URLError
from urllib.parse import urlencode
from urllib.request import ProxyHandler, Request, build_opener


BASE = 'http://localhost:8089'
REALM = Path(__file__).with_name('skytrack-realm.json')
CLIENTS = ('api-gateway', 'analytics-preferences-service', 'skytrack-web')
OPENER = build_opener(ProxyHandler({}))


def read_env(path):
    local = {}
    for line in path.read_text(encoding='utf-8-sig').splitlines():
        key, separator, value = line.strip().partition('=')
        if separator and key and not key.startswith('#'):
            value = value.strip()
            if len(value) >= 2 and value[0] in "\"'" and value[-1] == value[0]:
                value = value[1:-1]
            local[key.strip()] = value
    return local


def send(path, *, token=None, method='GET', payload=None, form=None):
    headers = {'Accept': 'application/json'}
    if token:
        headers['Authorization'] = f'Bearer {token}'
    body = None
    if form is not None:
        headers['Content-Type'] = 'application/x-www-form-urlencoded'
        body = urlencode(form).encode()
    if payload is not None:
        headers['Content-Type'] = 'application/json'
        body = json.dumps(payload).encode()
    with OPENER.open(Request(BASE + path, data=body, headers=headers, method=method), timeout=10) as response:
        content = response.read()
        return json.loads(content) if content else None


def update(env_file, apply):
    values = read_env(env_file)
    username = values['KEYCLOAK_ADMIN_USERNAME']
    password = values['KEYCLOAK_ADMIN_PASSWORD']
    if not username or not password:
        raise ValueError('Set the local Keycloak administrator credentials first.')
    token = send('/realms/master/protocol/openid-connect/token', method='POST', form={
        'client_id': 'admin-cli', 'grant_type': 'password', 'username': username, 'password': password,
    })['access_token']
    realm = json.loads(REALM.read_text(encoding='utf-8'))
    clients = {client['clientId']: client for client in realm['clients']}
    changes = []
    for client_id in CLIENTS:
        query = urlencode({'clientId': client_id})
        matches = [client for client in send(f'/admin/realms/skytrack/clients?{query}', token=token)
                   if client['clientId'] == client_id]
        if len(matches) != 1:
            raise ValueError(f'Expected exactly one existing client named {client_id}.')
        desired = next(mapper for mapper in clients[client_id]['protocolMappers']
                       if mapper['name'] == 'skytrack-api-audience')
        path = f"/admin/realms/skytrack/clients/{matches[0]['id']}/protocol-mappers/models"
        existing = [mapper for mapper in send(path, token=token) if mapper['name'] == desired['name']]
        if len(existing) > 1:
            raise ValueError(f'Resolve duplicate audience mappers on {client_id} before applying.')
        action = 'unchanged'
        if not existing:
            changes.append(('POST', path, desired))
            action = 'add audience mapper'
        elif any(existing[0].get(key) != value for key, value in desired.items() if key != 'config') or any(
                existing[0].get('config', {}).get(key) != value for key, value in desired['config'].items()):
            mapper = existing[0]
            changes.append(('PUT', f"{path}/{mapper['id']}", {**mapper, **desired}))
            action = 'update audience mapper'
        print(f'{client_id}: {action}')
    if apply:
        for method, path, payload in changes:
            send(path, token=token, method=method, payload=payload)
        print(f'Applied {len(changes)} change(s) to skytrack.')
    else:
        print('Dry run. Use --apply to write the listed changes.')


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--env-file', type=Path, default=Path('.env.keycloak.local'))
    parser.add_argument('--apply', action='store_true')
    args = parser.parse_args()
    try:
        update(args.env_file, args.apply)
    except HTTPError as error:
        sys.exit(f'Keycloak request failed with HTTP {error.code}. Check the local administrator and client settings.')
    except (URLError, OSError, ValueError, KeyError) as error:
        sys.exit(f'Keycloak update could not complete ({type(error).__name__}). Check the local env file and server.')
