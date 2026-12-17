"""Scoped acceptance: PowerShell wrappers from another directory and preserved demo state."""
import json
import os
import subprocess
import time
import uuid
from retailflow import ROOT, compose, run, FUNCTION
from smoke_test import login, request, eventually, cleanup


def wrapper(action):
    script=ROOT/'scripts'/f'{action}.ps1'
    if os.name=='nt':
        # Explicit child-process policy; does not alter user/machine execution settings.
        command=['powershell.exe','-NoProfile','-ExecutionPolicy','RemoteSigned','-File',str(script)]
    else:
        command=['bash',str(script.with_suffix('.sh'))]
    subprocess.run(command,cwd=ROOT/'.local',check=True,timeout=900)


def unrelated():
    result=run('docker','inspect','aissociation-db-1','--format','{{.Id}} {{.State.Status}} {{.State.FinishedAt}}',capture=True)
    return result.strip()


def main():
    ids=[]
    baseline=unrelated()
    try:
        manager=login('alex');maria=login('maria')
        task=request('POST','/api/tasks',manager,{'title':'Persistence acceptance '+str(uuid.uuid4()),'description':'Owned by the persistence test only.',
             'category':'OTHER','priority':'LOW','assignedTo':'00000000-0000-0000-0000-000000000002','dueDate':None,'version':None},expected=201)[0]
        ids.append(task['id'])
        inbox=eventually(lambda:[n for n in request('GET','/api/notifications',maria)[0] if n['taskId']==task['id']])
        history=eventually(lambda:[e for e in request('GET','/api/activity?taskId='+task['id'],manager)[0] if e['type']=='TASK_ASSIGNED'])
        wrapper('stop')
        states=json.loads(run('docker','inspect',FUNCTION,capture=True))[0]['State']
        assert not states['Running']
        running=compose('ps','--status','running','-q',capture=True).strip()
        assert not running,'A RetailFlow Compose service remained running after normal stop'
        assert unrelated()==baseline
        print('PASS: PowerShell stop from another directory stopped only RetailFlow services/function; volumes preserved',flush=True)
        wrapper('start')
        manager=login('alex');maria=login('maria')
        persisted=request('GET','/api/tasks/'+task['id'],manager)[0]
        assert persisted==task,'Persisted task/version changed across stop/start'
        assert any(n['id']==inbox[0]['id'] for n in request('GET','/api/notifications',maria)[0])
        assert any(e['eventId']==history[0]['eventId'] for e in request('GET','/api/activity?taskId='+task['id'],manager)[0])
        tasks=request('GET','/api/tasks',manager)[0]
        for suffix in ['1','2','3','4']:
            seed='10000000-0000-0000-0000-00000000000'+suffix
            assert sum(t['id']==seed for t in tasks)==1,'Seed task missing or duplicated'
        assert unrelated()==baseline
        report=request('GET','/api/tasks/report',manager)[0]
        assert task['id'].encode() in report
        print('PASS: PowerShell start from another directory; identical task/version, inbox and activity IDs, four unique seeds, real CSV and unrelated container unchanged',flush=True)
        subprocess.run(['powershell.exe','-NoProfile','-ExecutionPolicy','RemoteSigned','-File',str(ROOT/'scripts/smoke-test.ps1')],
                       cwd=ROOT/'.local',check=True,timeout=420) if os.name=='nt' else wrapper('smoke-test')
    finally:
        cleanup(ids)


if __name__=='__main__':main()
