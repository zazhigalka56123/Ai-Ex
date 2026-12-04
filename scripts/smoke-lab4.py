"""Проверка Kafka и файлов через работающий Compose; секреты не выводятся."""
import json
import os
from pathlib import Path
import re
import secrets
import shutil
import subprocess
import time
import urllib.error
import urllib.request
import uuid

ROOT = Path(__file__).resolve().parents[1]
env = {}
if (ROOT / '.env').exists():
    for line in (ROOT / '.env').read_text().splitlines():
        if line.strip() and not line.lstrip().startswith('#') and '=' in line:
            key, value = line.split('=', 1)
            env[key.strip()] = value.strip().strip('\"\'')
env.update(os.environ)
BASE = 'http://localhost:' + env.get('GATEWAY_PORT', '8081')
COMPOSE = ['docker-compose'] if shutil.which('docker-compose') else ['docker', 'compose']


def request(path, method='GET', body=None, token=None, content_type=None):
    headers = {}
    if token:
        headers['Authorization'] = 'Bearer ' + token
    if body is not None and not isinstance(body, bytes):
        body = json.dumps(body).encode()
        content_type = 'application/json'
    if content_type:
        headers['Content-Type'] = content_type
    req = urllib.request.Request(BASE + path, data=body, headers=headers, method=method)
    try:
        response = urllib.request.urlopen(req, timeout=30)
    except urllib.error.HTTPError as error:
        response = error
    with response:
        raw = response.read()
        result = json.loads(raw) if raw and 'json' in response.headers.get('Content-Type', '') else raw
        return response.status, result


def eventually(action, predicate):
    deadline = time.monotonic() + 120
    while time.monotonic() < deadline:
        result = action()
        if predicate(result):
            return result
        time.sleep(2)
    raise AssertionError('Ожидание результата превысило 120 секунд')


def kafka(command, data=None):
    return subprocess.run(COMPOSE + ['exec', '-T', 'kafka-1', '/opt/kafka/bin/' + command[0]] + command[1:],
                          input=data, text=True, capture_output=True, check=True, cwd=ROOT, timeout=60).stdout


status, session = request('/api/v1/auth/login', 'POST', {
    'email': env['BOOTSTRAP_ADMIN_EMAIL'], 'password': env['BOOTSTRAP_ADMIN_PASSWORD'],
})
assert status == 200, status
admin = session['accessToken']
password = secrets.token_urlsafe(24)
status, user = request('/api/v1/users', 'POST', {
    'email': f'lab4-{uuid.uuid4()}@example.com', 'displayName': 'Lab4 smoke', 'password': password,
}, admin)
assert status == 201, status
status, session = request('/api/v1/auth/login', 'POST', {'email': user['email'], 'password': password})
assert status == 200, status
token = session['accessToken']

content = 'Kafka + файлы\n'.encode()
boundary = 'aiex-' + uuid.uuid4().hex
multipart = (f'--{boundary}\r\nContent-Disposition: form-data; name="file"; filename="demo.txt"\r\n'
             'Content-Type: text/plain\r\n\r\n').encode() + content + f'\r\n--{boundary}--\r\n'.encode()
status, file = request('/api/v1/files', 'POST', multipart, token, 'multipart/form-data; boundary=' + boundary)
assert status == 201, (status, file)
path = '/api/v1/files/' + file['id']
assert request(path, token=token) == (200, content)
assert request(path + '/metadata', token=token)[1]['size'] == len(content)
assert request(path, token=admin)[0] == 404
assert request(path)[0] == 401
print('PASS: загрузка, скачивание, метаданные, изоляция владельцев и JWT')

status, persona = request('/api/v1/personas', 'POST', {'name': 'Kafka smoke', 'relationshipKind': 'FRIEND'}, token)
assert status == 201, status
assert request('/api/v1/personas/' + persona['id'], 'DELETE', token=token)[0] == 204
eventually(lambda: request('/api/v1/notifications', token=token),
           lambda result: result[0] == 200 and any(n['payload'].get('personaId') == persona['id'] for n in result[1]))
print('PASS: бизнес-транзакция → outbox → Kafka → история уведомлений')

idempotency_id = str(uuid.uuid4())
event = json.dumps({'id': idempotency_id, 'version': 1, 'command': {
    'recipientId': user['id'], 'type': 'PERSONA_READY', 'payload': {'smoke': True},
}})
kafka(['kafka-console-producer.sh', '--bootstrap-server', 'kafka-1:9092', '--topic', 'aiex.notifications.lifecycle.v1',
       '--producer-property', 'acks=all'], event + '\n' + event + '\n')
eventually(lambda: request('/api/v1/notifications', token=token),
           lambda result: result[0] == 200 and sum(n['id'] == idempotency_id for n in result[1]) == 1)
print('PASS: повторное Kafka-событие сохраняется с исходным ID один раз')

description = kafka(['kafka-topics.sh', '--bootstrap-server', 'kafka-1:9092', '--describe'])
for topic in ['lifecycle', 'consultations', 'moderation']:
    for suffix in ['', '.DLT']:
        name = f'aiex.notifications.{topic}.v1{suffix}'
        rows = [line for line in description.splitlines() if re.search(r'Topic:\s+' + re.escape(name) + r'\s', line)]
        assert len(rows) == 4, (name, rows)
        assert 'ReplicationFactor: 3' in rows[0], rows[0]
        for row in rows[1:]:
            for field in ['Replicas', 'Isr']:
                match = re.search(field + r':\s*([0-9,]+)', row)
                assert match and set(match.group(1).split(',')) == {'1', '2', '3'}, row
with urllib.request.urlopen('http://localhost:' + env.get('KAFKA_UI_PORT', '8090'), timeout=10) as response:
    assert response.status == 200
print('PASS: 3 брокера, 6 топиков, по 3 partition, RF=3, ISR=3, Kafka UI доступен')
