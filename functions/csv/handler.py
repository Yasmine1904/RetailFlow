"""Nuclio Python 3.12 handler. No database, network client or web framework."""
import csv
import io
import json
import math
from datetime import datetime, timezone

FIELDS = ('id', 'title', 'description', 'category', 'priority', 'status',
          'assignedTo', 'assigneeName', 'createdBy', 'createdAt', 'dueDate', 'completedAt', 'version')
TIMESTAMPS = {'createdAt', 'dueDate', 'completedAt'}


def utc_timestamp(value):
    """Accept ISO timestamps or Unix seconds/milliseconds; export ISO 8601 UTC."""
    if value is None or value == '':
        return ''
    if isinstance(value, bool):
        raise ValueError('Invalid timestamp')
    try:
        if isinstance(value, (int, float)):
            if not math.isfinite(value):
                raise ValueError('Invalid timestamp')
            seconds = value / 1000 if abs(value) >= 100_000_000_000 else value
            instant = datetime.fromtimestamp(seconds, timezone.utc)
        elif isinstance(value, str):
            instant = datetime.fromisoformat(value.replace('Z', '+00:00'))
            if instant.tzinfo is None:
                raise ValueError('Timestamp timezone required')
        else:
            raise ValueError('Invalid timestamp')
        return instant.astimezone(timezone.utc).isoformat().replace('+00:00', 'Z')
    except (OverflowError, OSError) as error:
        raise ValueError('Timestamp out of range') from error


def safe_cell(value):
    if value is None:
        return ''
    if isinstance(value, (dict, list, bool)):
        raise ValueError('Task fields must be scalar strings or numbers')
    text = str(value)
    # Leading whitespace and controls can conceal a spreadsheet formula.
    if text.lstrip().startswith(('=', '+', '-', '@')) or text.startswith(('\t', '\r', '\n')):
        text = "'" + text
    return text


def generate(payload):
    if not isinstance(payload, dict) or not isinstance(payload.get('tasks'), list):
        raise ValueError('Expected an object containing a tasks array')
    if len(payload['tasks']) > 10000:
        raise ValueError('At most 10000 tasks per report')
    output = io.StringIO(newline='')
    output.write('\ufeff')
    writer = csv.writer(output, lineterminator='\r\n')
    writer.writerow(FIELDS)
    for task in payload['tasks']:
        if not isinstance(task, dict) or not isinstance(task.get('id'), str) or not isinstance(task.get('title'), str):
            raise ValueError('Each task needs an id and title')
        if any(value is not None and not isinstance(value, (str, int, float)) for value in task.values()):
            raise ValueError('Invalid task field')
        writer.writerow(safe_cell(utc_timestamp(task.get(field)) if field in TIMESTAMPS else task.get(field)) for field in FIELDS)
    return output.getvalue()


def handler(context, event):
    try:
        body = event.body
        if isinstance(body, bytes):
            body = body.decode('utf-8')
        payload = json.loads(body) if isinstance(body, str) else body
        return context.Response(body=generate(payload), headers={'Content-Disposition': 'attachment; filename="retailflow-tasks.csv"'},
                                content_type='text/csv; charset=utf-8', status_code=200)
    except (ValueError, TypeError, UnicodeDecodeError):
        return context.Response(body=json.dumps({'status': 400, 'message': 'Invalid CSV task payload'}),
                                content_type='application/json', status_code=400)
