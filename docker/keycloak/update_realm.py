"""Apply SkyTrack account management and audience settings to the existing realm."""

import argparse
import json
import sys
from copy import deepcopy
from pathlib import Path
from urllib.error import HTTPError, URLError
from urllib.parse import quote, urlencode
from urllib.request import ProxyHandler, Request, build_opener


BASE = 'http://localhost:8089'
REALM = Path(__file__).with_name('skytrack-realm.json')
CLIENTS = ('api-gateway', 'analytics-preferences-service', 'skytrack-web')
ADMIN_REALM = '/admin/realms/skytrack'
REGISTRATION_SETTINGS = ('registrationAllowed', 'registrationEmailAsUsername', 'duplicateEmailsAllowed',
                         'verifyEmail', 'resetPasswordAllowed')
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


def registration_profile(current, realm):
    target = deepcopy(current)
    component = realm['components']['org.keycloak.userprofile.UserProfileProvider'][0]
    required = json.loads(component['config']['kc.user.profile.config'][0])
    for desired in required['attributes']:
        attribute = next((item for item in target['attributes'] if item['name'] == desired['name']), None)
        if attribute is None:
            target['attributes'].append(desired)
            continue
        if 'user' not in attribute.get('permissions', {}).get('edit', []):
            raise ValueError('The registration fields must be editable by users in the Keycloak user profile.')
        validations = attribute.setdefault('validations', {})
        for name, config in desired['validations'].items():
            validations.setdefault(name, config.copy())
        length = validations['length']
        length['max'] = min(int(length.get('max', 255)), desired['validations']['length']['max'])
        if 'required' in desired:
            condition = attribute.setdefault('required', {})
            condition['roles'] = sorted(set(condition.get('roles', [])) | {'user'})
            condition.pop('scopes', None)
    return target


def password_policy(existing, desired):
    policies = existing.split(' and ') if existing else []
    for rule in desired.split(' and '):
        name, _, argument = rule.partition('(')
        for index, current in enumerate(policies):
            if current.partition('(')[0].strip() == name:
                if name == 'length' and int(current.partition('(')[2].rstrip(') ')) < int(argument.rstrip(')')):
                    policies[index] = rule
                break
        else:
            policies.append(rule)
    return ' and '.join(policies)


def smtp_settings(current, values, rotate_password):
    defaults = {
        'host': ('HOST', 'mailpit'), 'port': ('PORT', '1025'),
        'from': ('FROM', 'no-reply@skytrack.local'), 'auth': ('AUTH', 'false'),
        'starttls': ('STARTTLS', 'false'), 'ssl': ('SSL', 'false'), 'user': ('USER', ''),
    }
    desired = {key: values.get('SKYTRACK_SMTP_' + name) or default for key, (name, default) in defaults.items()}
    desired['fromDisplayName'] = 'SkyTrack'
    if any(desired[key] not in ('true', 'false') for key in ('auth', 'starttls', 'ssl')):
        raise ValueError('SMTP authentication and TLS settings must be true or false.')
    authenticated = desired['auth'] == 'true'
    password = values.get('SKYTRACK_SMTP_PASSWORD')
    if desired['starttls'] == desired['ssl'] == 'true':
        raise ValueError('Choose one of SMTP STARTTLS and implicit TLS.')
    if desired['host'] != 'mailpit' and desired['starttls'] == desired['ssl'] == 'false':
        raise ValueError('Configure TLS for external SMTP.')
    if not authenticated:
        desired['user'] = ''
    if rotate_password and (not authenticated or not password):
        raise ValueError('SMTP password rotation requires authenticated SMTP and a local SMTP password.')
    changed = any(current.get(key, '') != value for key, value in desired.items())
    if not changed and not rotate_password:
        return None
    if authenticated:
        destination_changed = any(current.get(key, '') != desired[key] for key in
                                  ('host', 'port', 'from', 'auth', 'user', 'starttls', 'ssl'))
        existing_password = current.get('password') if not destination_changed else None
        if not desired['user'] or not (password or existing_password):
            raise ValueError('Set SMTP user and password in the local configuration for authenticated SMTP.')
        desired['authType'] = 'basic'
        desired['password'] = password or existing_password
    else:
        desired['password'] = ''
    return {**current, **desired}


def registration_group(token, realm, analytics_id, apply):
    desired = realm['groups'][0]
    role_name, = desired['clientRoles']['analytics-preferences-service']
    client_path = f'{ADMIN_REALM}/clients/{analytics_id}'
    role = send(f'{client_path}/roles/{quote(role_name, safe="")}', token=token)
    if role['composite']:
        raise ValueError('The registration role must contain only the existing regular user permission.')

    groups_path = ADMIN_REALM + '/groups'
    name = desired['name']
    query = urlencode({'search': name, 'exact': 'true', 'populateHierarchy': 'false'})

    def find_group():
        return next((group for group in send(f'{groups_path}?{query}', token=token)
                     if group['path'] == f'/{name}'), None)

    group = find_group()
    defaults = send(ADMIN_REALM + '/default-groups', token=token)
    if group:
        mappings = send(f'{groups_path}/{group["id"]}/role-mappings', token=token)
        direct_roles = mappings.get('realmMappings', []) + [
            assigned for client in mappings.get('clientMappings', {}).values() for assigned in client['mappings']
        ]
        if any(assigned['id'] != role['id'] for assigned in direct_roles):
            raise ValueError('The registration group has additional role mappings. Review the group in Keycloak.')
        if not direct_roles and send(f'{groups_path}/{group["id"]}/members?max=1', token=token):
            raise ValueError('The registration group already has members. Review the group before granting its role.')
    else:
        direct_roles = []

    # Check existing defaults before enabling registration, including client role composites.
    admin_role = send(f'{client_path}/roles/admin', token=token)
    default_role = send(ADMIN_REALM, token=token)['defaultRole']
    pending = [default_role]
    seen = set()
    while pending:
        candidate = pending.pop()
        if candidate['id'] == admin_role['id']:
            raise ValueError('The default realm role grants the SkyTrack administrator role.')
        if candidate['composite'] and candidate['id'] not in seen:
            seen.add(candidate['id'])
            pending.extend(send(f'{ADMIN_REALM}/roles-by-id/{candidate["id"]}/composites', token=token))
    for default in defaults:
        effective = send(f'{groups_path}/{default["id"]}/role-mappings/clients/{analytics_id}/composite', token=token)
        if any(assigned['id'] == admin_role['id'] for assigned in effective):
            raise ValueError('An existing default group grants the SkyTrack administrator role.')

    is_default = group and any(default['id'] == group['id'] for default in defaults)
    if group and direct_roles and is_default:
        print('Registration group unchanged.')
        return

    print('Configure the default registration group with the Analytics user role.')
    if not apply:
        return
    if group is None:
        send(groups_path, token=token, method='POST', payload={'name': name})
        group = find_group()
        if group is None:
            raise ValueError('Keycloak did not return the newly created registration group.')
    group_id = group['id']
    if not direct_roles:
        send(f'{groups_path}/{group_id}/role-mappings/clients/{analytics_id}', token=token,
             method='POST', payload=[role])
    if not is_default:
        send(f'{ADMIN_REALM}/default-groups/{group_id}', token=token, method='PUT')


def user_service_client(token, secret, apply):
    """User Service deletes accounts with its own client, limited to the manage-users role."""
    if not secret:
        print('user-service: skipped, SKYTRACK_USER_SERVICE_CLIENT_SECRET is not set')
        return
    clients_path = ADMIN_REALM + '/clients'

    def find_client(client_id):
        return next((client for client in send(f'{clients_path}?{urlencode({"clientId": client_id})}', token=token)
                     if client['clientId'] == client_id), None)

    desired = {
        'clientId': 'user-service', 'enabled': True, 'protocol': 'openid-connect', 'publicClient': False,
        'clientAuthenticatorType': 'client-secret', 'secret': secret, 'standardFlowEnabled': False,
        'implicitFlowEnabled': False, 'directAccessGrantsEnabled': False, 'serviceAccountsEnabled': True,
    }
    client = find_client('user-service')
    if client is None:
        print('user-service: create client with the manage-users role')
        if not apply:
            return
        send(clients_path, token=token, method='POST', payload=desired)
        client = find_client('user-service')
    elif any(client.get(key) != value for key, value in desired.items()):
        print('user-service: update client')
        if apply:
            send(f'{clients_path}/{client["id"]}', token=token, method='PUT', payload={**client, **desired})
        elif not client.get('serviceAccountsEnabled'):
            return
    else:
        print('user-service: client unchanged')

    client_path = f'{clients_path}/{client["id"]}'
    default_scopes = f'{client_path}/default-client-scopes'
    admin_scope = next((scope for scope in send(ADMIN_REALM + '/client-scopes', token=token)
                        if scope['name'] == 'kc-admin-api'), None)
    if admin_scope is not None and not any(
            scope['id'] == admin_scope['id'] for scope in send(default_scopes, token=token)):
        print('user-service: assign the kc-admin-api audience scope')
        if apply:
            send(f'{default_scopes}/{admin_scope["id"]}', token=token, method='PUT')

    account = send(f'{client_path}/service-account-user', token=token)
    management_id = find_client('realm-management')['id']
    mapping = f'{ADMIN_REALM}/users/{account["id"]}/role-mappings/clients/{management_id}'
    if any(role['name'] == 'manage-users' for role in send(mapping, token=token)):
        print('user-service: role unchanged')
        return
    print('user-service: grant manage-users')
    if apply:
        role = send(f'{clients_path}/{management_id}/roles/manage-users', token=token)
        send(mapping, token=token, method='POST', payload=[role])


def update(env_file, apply, rotate_smtp_password=False, user_service_only=False):
    values = read_env(env_file)
    username = values['KEYCLOAK_ADMIN_USERNAME']
    password = values['KEYCLOAK_ADMIN_PASSWORD']
    if not username or not password:
        raise ValueError('Set the local Keycloak administrator credentials first.')
    token = send('/realms/master/protocol/openid-connect/token', method='POST', form={
        'client_id': 'admin-cli', 'grant_type': 'password', 'username': username, 'password': password,
    })['access_token']
    if user_service_only:
        user_service_client(token, values.get('SKYTRACK_USER_SERVICE_CLIENT_SECRET'), apply)
        return

    realm = json.loads(REALM.read_text(encoding='utf-8'))
    clients = {client['clientId']: client for client in realm['clients']}
    changes = []
    client_ids = {}
    for client_id in CLIENTS:
        query = urlencode({'clientId': client_id})
        matches = [client for client in send(f'/admin/realms/skytrack/clients?{query}', token=token)
                   if client['clientId'] == client_id]
        if len(matches) != 1:
            raise ValueError(f'Expected exactly one existing client named {client_id}.')
        client_ids[client_id] = matches[0]['id']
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
            merged = {**mapper, **desired, 'config': {**mapper.get('config', {}), **desired['config']}}
            changes.append(('PUT', f"{path}/{mapper['id']}", merged))
            action = 'update audience mapper'
        print(f'{client_id}: {action}')
    profile_path = ADMIN_REALM + '/users/profile'
    profile = send(profile_path, token=token)
    updated_profile = registration_profile(profile, realm)
    if profile != updated_profile:
        changes.append(('PUT', profile_path, updated_profile))
    print('Registration fields: ' + ('unchanged' if profile == updated_profile else 'update validation'))

    current = send(ADMIN_REALM, token=token)
    settings = {key: realm[key] for key in REGISTRATION_SETTINGS}
    settings['passwordPolicy'] = password_policy(current.get('passwordPolicy'), realm['passwordPolicy'])
    settings['attributes'] = {**current.get('attributes', {}), **realm['attributes']}
    smtp = smtp_settings(current.get('smtpServer') or {}, values, rotate_smtp_password)
    if smtp is not None:
        settings['smtpServer'] = smtp
    settings = {key: value for key, value in settings.items() if current.get(key) != value}
    if settings:
        changes.append(('PUT', ADMIN_REALM, settings))
    print('Registration settings: ' + ('update' if settings else 'unchanged'))
    print('SMTP delivery: ' + ('update' if smtp is not None else 'unchanged'))

    registration_group(token, realm, client_ids['analytics-preferences-service'], apply)
    user_service_client(token, values.get('SKYTRACK_USER_SERVICE_CLIENT_SECRET'), apply)
    if apply:
        for method, path, payload in changes:
            send(path, token=token, method=method, payload=payload)
        print('SkyTrack realm update complete.')
    else:
        print('Dry run. Use --apply to write the listed changes.')


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--env-file', type=Path, default=Path('.env.keycloak.local'))
    parser.add_argument('--apply', action='store_true')
    parser.add_argument('--user-service-only', action='store_true',
                        help='Limit the update to the User Service client and service account.')
    parser.add_argument('--rotate-smtp-password', action='store_true',
                        help='Write the configured SMTP password even if the delivery settings are unchanged.')
    args = parser.parse_args()
    try:
        update(args.env_file, args.apply, args.rotate_smtp_password, args.user_service_only)
    except HTTPError as error:
        sys.exit(f'Keycloak request failed with HTTP {error.code}. Check the local administrator and client settings.')
    except ValueError as error:
        if isinstance(error, json.JSONDecodeError):
            sys.exit('Keycloak configuration contains invalid JSON.')
        sys.exit(str(error))
    except (URLError, OSError, KeyError) as error:
        sys.exit(f'Keycloak update could not complete ({type(error).__name__}). Check the local env file and server.')
