"""Real concurrent optimistic locking and no-op business-event acceptance."""
from concurrent.futures import ThreadPoolExecutor
import json
import threading
import time
import urllib.error
import urllib.request
import uuid
from smoke_test import BASE, login, request, eventually, cleanup


def main():
    ids=[]
    try:
        manager=login('alex');maria=login('maria')
        payload={'title':'Concurrency acceptance '+str(uuid.uuid4()),'description':'Owned by this test.',
                 'category':'OTHER','priority':'LOW','assignedTo':'00000000-0000-0000-0000-000000000002','dueDate':None,'version':None}
        task=request('POST','/api/tasks',manager,payload,expected=201)[0];ids.append(task['id'])
        path='/api/tasks/'+task['id']
        eventually(lambda:len(request('GET','/api/activity?taskId='+task['id'],manager)[0])==2)
        original_inbox=eventually(lambda:[n for n in request('GET','/api/notifications',maria)[0] if n['taskId']==task['id']])
        unchanged=request('PUT',path,manager,{**payload,'version':task['version']})[0]
        assert unchanged==task,'A no-op changed the task/version'
        barrier=threading.Barrier(2)
        def edit(number):
            body={**payload,'title':payload['title']+' edit '+str(number),'version':task['version']}
            req=urllib.request.Request(BASE+path,method='PUT',data=json.dumps(body).encode(),
                                       headers={'Content-Type':'application/json','Authorization':'Bearer '+manager})
            barrier.wait(timeout=10)
            try:
                with urllib.request.urlopen(req,timeout=25) as response:return response.status
            except urllib.error.HTTPError as error:return error.code
        with ThreadPoolExecutor(max_workers=2) as pool:statuses=list(pool.map(edit,[1,2]))
        assert sorted(statuses)==[200,409],f'Unexpected concurrent result: {statuses}'
        persisted=request('GET',path,manager)[0]
        assert persisted['version']==task['version']+1
        eventually(lambda:len(request('GET','/api/activity?taskId='+task['id'],manager)[0])==3)
        time.sleep(1)
        history=request('GET','/api/activity?taskId='+task['id'],manager)[0]
        assert sorted(e['type'] for e in history)==['TASK_ASSIGNED','TASK_CREATED','TASK_UPDATED']
        inbox=[n for n in request('GET','/api/notifications',maria)[0] if n['taskId']==task['id']]
        assert len(inbox)==1 and inbox[0]['id']==original_inbox[0]['id']
        print('PASS: two concurrent real PUTs return 200/409, version increases once; no-op/same-assignee edits add no business notification/event')
    finally:cleanup(ids)


if __name__=='__main__':main()
