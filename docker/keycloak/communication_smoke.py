"""Local Docker verification for Feign, weather analytics and the RabbitMQ workshop."""

import argparse
import base64
from datetime import datetime, timedelta, timezone
import json
import os
from pathlib import Path
import subprocess
import sys
import time
from urllib.parse import urlencode
from uuid import uuid4

from security_smoke import GATEWAY, UI, api, exchange, expect, token
from update_realm import read_env


COMPOSE = ['docker', 'compose', '--env-file', '.env.keycloak.local']


def compose(*args):
    return subprocess.check_output(COMPOSE + list(args), stderr=subprocess.STDOUT, timeout=120).decode()


def queue(name):
    listing = compose('exec', '-T', 'rabbitmq', 'rabbitmqctl', '-q', 'list_queues', 'name', 'messages_ready', 'consumers')
    for line in listing.splitlines():
        fields = line.split()
        if len(fields) == 3 and fields[0] == name:
            return int(fields[1]), int(fields[2])
    raise AssertionError(f'Queue not found: {name}')


def wait_for(description, condition, timeout=90):
    limit = time.monotonic() + timeout
    while time.monotonic() < limit:
        if condition():
            return
        time.sleep(2)
    raise AssertionError(f'Timed out waiting for {description}')


def forecast(admin, user):
    region = api('/api/regions', 201, token=admin, method='POST', body={'name': 'Communication ' + uuid4().hex[:8], 'country': 'Tunisia'})
    region_id = region['id']
    try:
        city = api('/api/cities', 201, token=admin, method='POST', body={
            'name': 'Communication test', 'latitude': 36.8, 'longitude': 10.2, 'regionId': region_id,
        })
        try:
            data = {'cityId': city['id'], 'date': datetime.now(timezone.utc).date().isoformat(), 'summary': 'Communication test',
                    'weatherDetail': {'temperature': 22, 'humidity': 50, 'windSpeed': 10, 'pressure': 1015}}
            api('/api/forecasts', 404, token=admin, method='POST', body={**data, 'cityId': 9_000_000_000})
            saved = api('/api/forecasts', 201, token=admin, method='POST', body=data)
            path = f"/api/forecasts/{saved['id']}"
            try:
                assert api(path + '/details', 200, token=user)['city']['id'] == city['id']
                api(path, 200, token=admin, method='PUT', body={**data, 'summary': 'Communication test updated'})
            finally:
                api(path, 204, token=admin, method='DELETE')
            alert = api('/api/alerts', 201, token=admin, method='POST', body={
                'cityId': city['id'], 'type': 'Communication test', 'severity': 'LOW',
            })
            api(f"/api/alerts/{alert['id']}", 204, token=admin, method='DELETE')
        finally:
            api(f"/api/cities/{city['id']}", 204, token=admin, method='DELETE')
    finally:
        api(f'/api/regions/{region_id}', 204, token=admin, method='DELETE')
    print('Forecast validation, enrichment, CRUD and Alert location lookup passed through Eureka.', flush=True)


def weather(admin, user, pause):
    station_id = 'comms-' + uuid4().hex[:8]
    station_path = f'/api/analytics/stations/{station_id}'
    api('/api/analytics/stations', 401)
    api(station_path + '/ingestion', 403, token=user)
    api('/api/analytics/stations/missing-' + station_id, 404, token=user)
    api('/api/stations', 201, token=admin, method='POST', body={'id': station_id, 'name': 'Communication demo ' + station_id})
    assert api(station_path, 200, token=user)['id'] == station_id
    assert any(row['id'] == station_id for row in api('/api/analytics/stations', 200, token=user))
    now = datetime.now(timezone.utc).replace(second=0, microsecond=0)
    query = urlencode({'from': (now - timedelta(minutes=5)).isoformat(), 'to': (now + timedelta(minutes=5)).isoformat()})
    summary_path = station_path + '/summary?' + query
    empty = api(summary_path, 200, token=user)
    assert empty['measurementCount'] == 0 and empty['averageTemperature'] is None and empty['points'] == []

    if pause:
        compose('stop', 'analytics-preferences-service')
    try:
        pending, consumers = queue('sensorQueue')
        if pause:
            assert consumers == 0, 'Unexpected other measurement consumer'
        for temperature, humidity, timestamp in [(10, 40, now - timedelta(minutes=1)), (30, 60, now), (30, 60, now)]:
            api(f'/api/stations/{station_id}/measurements', 201, token=admin, method='POST', body={
                'timestamp': timestamp.isoformat(), 'temperature': temperature, 'humidity': humidity, 'rainfall': 0,
            })
        if pause:
            wait_for('three queued deliveries without Analytics', lambda: queue('sensorQueue')[0] >= pending + 3)
            print('Analytics stopped. RabbitMQ kept three deliveries ready.', flush=True)
    finally:
        if pause:
            compose('start', 'analytics-preferences-service')

    def processed():
        status, result = exchange(UI + station_path + '/ingestion', headers={'Authorization': f'Bearer {admin}'})
        return status == 200 and result['processedMeasurements'] == 2 and queue('sensorQueue')[0] == 0

    wait_for('two distinct MongoDB receipts and drained queue', processed)
    summary = api(summary_path, 200, token=user)
    factor, offset = (1.8, 32) if summary['temperatureUnit'] == 'FAHRENHEIT' else (1, 0)
    assert summary['measurementCount'] == 2 and summary['averageHumidity'] == 50 and summary['totalRainfall'] is None
    assert [summary[key] for key in ('minimumTemperature', 'averageTemperature', 'maximumTemperature')] == [v * factor + offset for v in (10, 20, 30)]
    narrower = urlencode({'from': now.isoformat(), 'to': (now + timedelta(minutes=5)).isoformat()})
    assert api(station_path + '/summary?' + narrower, 200, token=user)['measurementCount'] == 1
    print(f'Weather statistics, time filtering, and two unique MongoDB receipts passed for {station_id}.', flush=True)


def dead_letter(values):
    count, _ = queue('sensorQueue.dlq')
    username = values.get('RABBITMQ_USERNAME') or os.environ.get('RABBITMQ_USERNAME') or 'guest'
    password = values.get('RABBITMQ_PASSWORD') or os.environ.get('RABBITMQ_PASSWORD') or 'guest'
    basic = base64.b64encode(f'{username}:{password}'.encode()).decode()
    status, result = exchange('http://localhost:15672/api/exchanges/%2F/amq.default/publish', method='POST',
                              headers={'Authorization': f'Basic {basic}', 'Content-Type': 'application/json'},
                              data=json.dumps({'properties': {'delivery_mode': 2, 'content_type': 'application/json',
                                                            'message_id': 'communication-invalid-' + uuid4().hex},
                                               'routing_key': 'sensorQueue', 'payload': '{invalid',
                                               'payload_encoding': 'string'}).encode())
    expect(status, 200, 'RabbitMQ invalid test event publication')
    assert result['routed']
    wait_for('dead-letter recovery', lambda: queue('sensorQueue.dlq')[0] > count)
    print('Malformed event reached sensorQueue.dlq after bounded retry; the test event was retained.', flush=True)


def main(args):
    values = read_env(Path('.env.keycloak.local'))
    admin, user = (token('analytics-preferences-service', values['SKYTRACK_ANALYTICS_CLIENT_SECRET'], {
        'grant_type': 'password', 'username': f'skytrack-{role}', 'password': values[f'SKYTRACK_DEMO_{role.upper()}_PASSWORD'],
    }) for role in ('admin', 'user'))
    machine = token('api-gateway', values['SKYTRACK_GATEWAY_CLIENT_SECRET'], {'grant_type': 'client_credentials'})
    api('/api/analytics/stations', 403, token=machine)
    api('/api/preferences/another-user', 403, token=user)
    for name in ('gateway', 'location', 'forecast', 'alert', 'iot', 'analytics', 'event', 'eureka'):
        assert api(f'/health/{name}', 200)['status'] == 'UP'
    for service in ('location-service', 'forecast-service', 'alert-notification-service',
                    'iot-sensor-service', 'analytics-preferences-service', 'event-service'):
        status, schema = exchange(f'{GATEWAY}/{service}/v3/api-docs')
        expect(status, 200, f'{service} OpenAPI')
        assert schema['paths'] and schema['servers'][0]['url'] == '/'
    forecast(admin, user)
    weather(admin, user, args.pause_analytics)
    if args.dead_letter:
        dead_letter(values)


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--pause-analytics', action='store_true', help='Stop and restart Analytics during the RabbitMQ demonstration.')
    parser.add_argument('--dead-letter', action='store_true', help='Leave one deliberately invalid message in the dead-letter queue.')
    try:
        main(parser.parse_args())
    except AssertionError as error:
        sys.exit(str(error))
    except Exception as error:
        sys.exit(f'Communication smoke stopped ({type(error).__name__}). Check the local stack.')
