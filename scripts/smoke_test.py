"""Real localhost acceptance checks. Run only against a running RetailFlow demo."""
from pathlib import Path
import argparse
import base64
import csv
from datetime import datetime
import io
import json
import subprocess
import sys
import time
import urllib.error
import urllib.parse
import urllib.request
import uuid
from retailflow import ROOT, compose, run, FUNCTION

BASE = 'http://localhost:8080'


def request(method, path, token=None, data=None, expected=200):
    headers = {'Content-Type': 'application/json'}
    if token: headers['Authorization'] = 'Bearer '+token
    req = urllib.request.Request(BASE+path, method=method, headers=headers, data=None if data is None else json.dumps(data).encode())
    try:
        with urllib.request.urlopen(req, timeout=20) as res:
            raw = res.read()
            assert res.status == expected, f'{method} {path}: {res.status}, expected {expected}'
            body = json.loads(raw) if 'json' in res.headers.get('Content-Type','') and raw else raw
            return body, dict(res.headers)
    except urllib.error.HTTPError as error:
        assert error.code == expected, f'{method} {path}: HTTP {error.code}, expected {expected}'
        return None, {}


def login(username):
    return request('POST','/api/auth/login',data={'username':username,'password':'Demo123!'})[0]['token']


def eventually(check, seconds=40):
    deadline=time.monotonic()+seconds
    last=''
    while time.monotonic()<deadline:
        try:
            result=check()
            if result: return result
        except (AssertionError, OSError) as error:
            last=str(error)
        time.sleep(1)
    raise AssertionError('Timed out waiting for asynchronous delivery: '+last)


def broker_api(method,path,data=None):
    env=dict(line.split('=',1) for line in (ROOT/'.env').read_text().splitlines() if '=' in line and not line.startswith('#'))
    auth=base64.b64encode((env['RABBIT_USER']+':'+env['RABBIT_PASSWORD']).encode()).decode()
    headers={'Authorization':'Basic '+auth,'Content-Type':'application/json'}
    req=urllib.request.Request('http://localhost:15672/api'+path,method=method,headers=headers,data=None if data is None else json.dumps(data).encode())
    with urllib.request.urlopen(req,timeout=10) as res: return json.load(res)


def publish_notification(payload):
    result=broker_api('POST','/exchanges/%2F/retailflow.notifications/publish',{'properties':{'delivery_mode':2,'content_type':'application/json'},'routing_key':'notification.create','payload':json.dumps(payload),'payload_encoding':'string'})
    assert result['routed']


def kafka_send(payload):
    result=subprocess.run(['docker','compose','--project-directory',str(ROOT),'--project-name','retailflow','exec','-T','kafka',
                           '/opt/kafka/bin/kafka-console-producer.sh','--bootstrap-server','kafka:9092','--topic','retailflow.task.events'],
                          input=json.dumps(payload)+'\n',text=True,cwd=ROOT,timeout=30,capture_output=True)
    assert result.returncode==0,'Kafka test publication failed'


def cleanup(ids):
    if not ids:return
    literals=','.join("'"+str(uuid.UUID(value))+"'" for value in ids)
    for database,table,column in [('task','tasks','id'),('notification','notifications','task_id'),('activity','activity_events','task_id')]:
        compose('exec','-T','postgres','psql','-v','ON_ERROR_STOP=1','-U','retailflow_admin','-d','retailflow_'+database,'-c',f'DELETE FROM {table} WHERE {column} IN ({literals})',capture=True)


def main():
    parser=argparse.ArgumentParser();parser.add_argument('--brokers',action='store_true');parser.add_argument('--faas-failure',action='store_true');args=parser.parse_args()
    created=[]
    try:
        manager=login('alex');maria=login('maria');andrei=login('andrei')
        request('DELETE','/api/tasks/10000000-0000-0000-0000-000000000001',manager,expected=400)
        request('POST','/api/tasks/report',manager,expected=405)
        request('GET','/api/tasks/unknown/route',manager,expected=404)
        request('POST','/api/auth/login',data={'username':'alex','password':'wrong'},expected=401)
        for token in [None,'bad-token']:request('GET','/api/tasks',token,expected=401)
        # Generate a correctly signed expired JWT using only the local Auth key, never print it.
        from jwt_test_token import signed_token
        request('GET','/api/tasks',signed_token(expired=True),expected=401)
        request('GET','/api/tasks',signed_token(issuer='wrong'),expected=401)
        request('GET','/api/tasks',signed_token(audience='wrong'),expected=401)
        request('GET','/api/tasks',signed_token(audience=None),expected=401)
        request('GET','/api/activity',maria,expected=403)
        request('GET','/api/employees',maria,expected=403)
        request('GET','/api/tasks/report',maria,expected=403)
        employees=request('GET','/api/employees',manager)[0]
        employee=next(e for e in employees if e['username']=='maria')['id']
        instances=set()
        for _ in range(12):
            _,headers=request('GET','/api/tasks',manager);instances.add(next(v for k,v in headers.items() if k.lower()=='x-instance-id'))
        assert instances=={'task-1','task-2'},f'Unexpected task instances: {instances}'
        print('PASS: authentication, role checks, both Nginx task instances')
        payload={'title':'=Smoke, "Unicode Țară"','description':'=formula\nMilk, "fresh"','category':'OTHER','priority':'HIGH','assignedTo':None,'dueDate':None}
        request('POST','/api/tasks',maria,payload,expected=403)
        request('POST','/api/tasks',manager,{**payload,'title':''},expected=400)
        request('POST','/api/tasks',manager,{**payload,'assignedTo':'00000000-0000-0000-0000-000000000001'},expected=400)
        task=request('POST','/api/tasks',manager,payload,expected=201)[0];created.append(task['id']);path='/api/tasks/'+task['id']
        request('PATCH',path+'/status',maria,{'status':'IN_PROGRESS','version':task['version']},expected=404)
        updated=request('PUT',path,manager,{**payload,'title':'=Smoke updated','version':task['version']})[0]
        request('PUT',path,manager,{**payload,'version':task['version']},expected=409)
        assigned=request('PUT',path,manager,{**payload,'title':updated['title'],'assignedTo':employee,'version':updated['version']})[0]
        request('GET',path,andrei,expected=404)
        assert all(t['assignedTo']==employee for t in request('GET','/api/tasks',maria)[0])
        request('PATCH',path+'/status',maria,{'status':'COMPLETED','version':assigned['version']},expected=409)
        started=request('PATCH',path+'/status',maria,{'status':'IN_PROGRESS','version':assigned['version']})[0]
        completed=request('PATCH',path+'/status',maria,{'status':'COMPLETED','version':started['version']})[0]
        assert completed['completedAt']
        request('PATCH',path+'/status',maria,{'status':'TODO','version':completed['version']},expected=409)
        request('DELETE',path+'?version='+str(completed['version']),manager,expected=409)
        notifications=eventually(lambda:[n for n in request('GET','/api/notifications',maria)[0] if n['taskId']==task['id']])
        assert len(notifications)==1
        nid=notifications[0]['id']
        request('PATCH','/api/notifications/'+nid+'/read',andrei,expected=404)
        read=request('PATCH','/api/notifications/'+nid+'/read',maria)[0];assert read['readAt']
        assert not any(n['id']==nid for n in request('GET','/api/notifications',andrei)[0])
        eventually(lambda:any(n['taskId']==task['id'] for n in request('GET','/api/notifications',manager)[0]))
        actions={'TASK_CREATED','TASK_UPDATED','TASK_ASSIGNED','TASK_STARTED','TASK_COMPLETED'}
        eventually(lambda:actions.issubset({e['type'] for e in request('GET','/api/activity?taskId='+task['id'],manager)[0]}))
        csv_data,headers=request('GET','/api/tasks/report?category=OTHER',manager)
        rows=list(csv.DictReader(io.StringIO(csv_data.decode('utf-8-sig'))))
        row=next(r for r in rows if r['id']==task['id']);assert row['title'].startswith("'=") and '\n' in row['description'] and 'fresh' in row['description']
        assert row['createdAt'].endswith('Z') and row['completedAt'].endswith('Z')
        assert datetime.fromisoformat(row['createdAt'].replace('Z','+00:00'))==datetime.fromisoformat(completed['createdAt'].replace('Z','+00:00'))
        assert datetime.fromisoformat(row['completedAt'].replace('Z','+00:00'))==datetime.fromisoformat(completed['completedAt'].replace('Z','+00:00'))
        assert any(k.lower()=='content-disposition' for k in headers)
        deleted=request('POST','/api/tasks',manager,{**payload,'title':'Smoke deletion'},expected=201)[0];created.append(deleted['id'])
        request('DELETE','/api/tasks/'+deleted['id']+'?version='+str(deleted['version']),manager,expected=204)
        eventually(lambda:any(e['type']=='TASK_DELETED' for e in request('GET','/api/activity?taskId='+deleted['id'],manager)[0]))
        print('PASS: ownership, task rules, optimistic conflict, RabbitMQ delivery, Kafka history, Nuclio CSV')
        if args.brokers:
            broker_checks(manager,maria,task['id'],employee)
            transient_database_checks(manager,maria,task['id'],employee)
        if args.faas_failure:
            try:
                run('docker','stop',FUNCTION,capture=True)
                request('GET','/api/tasks/report',manager,expected=503)
            finally:run('docker','start',FUNCTION,capture=True)
            print('PASS: stopped FaaS returns 503')
    finally:
        cleanup(created)


def broker_checks(manager,maria,task_id,recipient):
    message={'messageId':str(uuid.uuid4()),'taskId':task_id,'recipientId':recipient,'type':'TASK_ASSIGNED','message':'Smoke duplicate and backlog test','timestamp':'2026-11-30T12:00:00Z'}
    try:
        compose('stop','notification-service',capture=True)
        before=broker_api('GET','/queues/%2F/retailflow.notification.queue')['messages_ready']
        publish_notification(message);publish_notification(message)
        eventually(lambda:broker_api('GET','/queues/%2F/retailflow.notification.queue')['messages_ready']>=before+2)
    finally:compose('start','notification-service',capture=True)
    eventually(lambda:len([n for n in request('GET','/api/notifications',maria)[0] if n['id']==message['messageId']])==1,seconds=90)
    before=broker_api('GET','/queues/%2F/retailflow.notification.dlq')['messages']
    publish_notification({'messageId':str(uuid.uuid4()),'type':'INVALID'})
    eventually(lambda:broker_api('GET','/queues/%2F/retailflow.notification.dlq')['messages']>before)
    event={'eventId':str(uuid.uuid4()),'taskId':task_id,'actorId':'00000000-0000-0000-0000-000000000001','actor':'alex','type':'TASK_UPDATED','title':'Smoke replay','timestamp':'2026-11-30T12:00:00Z','details':{'source':'smoke'}}
    kafka_send(event);kafka_send(event)
    eventually(lambda:len([e for e in request('GET','/api/activity?taskId='+task_id,manager)[0] if e['eventId']==event['eventId']])==1)
    before=compose('exec','-T','kafka','/opt/kafka/bin/kafka-get-offsets.sh','--bootstrap-server','kafka:9092','--topic','retailflow.task.events.DLT',capture=True)
    kafka_send({'eventId':str(uuid.uuid4()),'type':'INVALID'})
    eventually(lambda:compose('exec','-T','kafka','/opt/kafka/bin/kafka-get-offsets.sh','--bootstrap-server','kafka:9092','--topic','retailflow.task.events.DLT',capture=True)!=before)
    print('PASS: Rabbit backlog, message deduplication, DLQ; Kafka duplicate replay and DLT')


def database_access(service, enabled):
    if service not in ['notification','activity']:
        raise ValueError('Only the two acceptance-test consumer databases may be controlled')
    name='retailflow_'+service
    sql=f'GRANT CONNECT ON DATABASE {name} TO {name}' if enabled else f'REVOKE CONNECT ON DATABASE {name} FROM {name}'
    compose('exec','-T','postgres','psql','-v','ON_ERROR_STOP=1','-U','retailflow_admin','-d','postgres','-c',sql,capture=True)
    if not enabled:
        compose('exec','-T','postgres','psql','-v','ON_ERROR_STOP=1','-U','retailflow_admin','-d','postgres','-c',
                f"SELECT pg_terminate_backend(pid) FROM pg_stat_activity WHERE datname='{name}' AND usename='{name}' AND pid<>pg_backend_pid()",capture=True)


def transient_database_checks(manager,maria,task_id,recipient):
    """Keep listeners/brokers running; fail only each consumer's own DB, then restore in finally."""
    message={'messageId':str(uuid.uuid4()),'taskId':task_id,'recipientId':recipient,'type':'TASK_ASSIGNED',
             'message':'Smoke bounded database retry','timestamp':'2026-11-30T12:00:00Z'}
    before=broker_api('GET','/queues/%2F/retailflow.notification.dlq')['messages']
    try:
        database_access('notification',False)
        publish_notification(message)
        eventually(lambda:broker_api('GET','/queues/%2F/retailflow.notification.dlq')['messages']>before,seconds=90)
    finally:
        database_access('notification',True)
    eventually(lambda:request('GET','/api/notifications',maria)[0] is not None,seconds=60)
    assert not any(n['id']==message['messageId'] for n in request('GET','/api/notifications',maria)[0])
    before=compose('exec','-T','kafka','/opt/kafka/bin/kafka-get-offsets.sh','--bootstrap-server','kafka:9092','--topic','retailflow.task.events.DLT',capture=True)
    event={'eventId':str(uuid.uuid4()),'taskId':task_id,'actorId':'00000000-0000-0000-0000-000000000001','actor':'alex',
           'type':'TASK_UPDATED','title':'Smoke bounded database retry','timestamp':'2026-11-30T12:00:00Z','details':{'source':'smoke-db-outage'}}
    try:
        database_access('activity',False)
        kafka_send(event)
        eventually(lambda:compose('exec','-T','kafka','/opt/kafka/bin/kafka-get-offsets.sh','--bootstrap-server','kafka:9092',
                                  '--topic','retailflow.task.events.DLT',capture=True)!=before,seconds=90)
    finally:
        database_access('activity',True)
    eventually(lambda:request('GET','/api/activity',manager)[0] is not None,seconds=60)
    assert not any(e['eventId']==event['eventId'] for e in request('GET','/api/activity?taskId='+task_id,manager)[0])
    print('PASS: transient consumer-DB failures exhaust bounded retry into DLQ/DLT; both DB permissions restored')


if __name__=='__main__':
    try:main()
    except Exception as error:
        print(f'SMOKE FAILED: {type(error).__name__}: {error}',file=sys.stderr);sys.exit(1)
