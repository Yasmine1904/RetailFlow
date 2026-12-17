"""Observe a real Task command survive a RabbitMQ container restart before delivery."""
import uuid
from retailflow import compose
from smoke_test import login, request, eventually, broker_api, cleanup


def main():
    ids=[]
    queue='/queues/%2F/retailflow.notification.queue'
    try:
        manager=login('alex');maria=login('maria')
        compose('stop','notification-service',capture=True)
        before=broker_api('GET',queue)['messages_ready']
        task=request('POST','/api/tasks',manager,{'title':'Broker persistence acceptance '+str(uuid.uuid4()),
             'description':'Owned by this test only.','category':'OTHER','priority':'LOW',
             'assignedTo':'00000000-0000-0000-0000-000000000002','dueDate':None,'version':None},expected=201)[0]
        ids.append(task['id'])
        eventually(lambda:broker_api('GET',queue)['messages_ready']>=before+1)
        compose('restart','rabbitmq',capture=True)
        def recovered_queue():
            state=broker_api('GET',queue)
            return state if state.get('durable') and state.get('messages_ready',0)>=before+1 else None
        restored=eventually(recovered_queue,seconds=90)
        assert restored['durable'] and restored['messages_ready']>=before+1
        print('PASS: durable Rabbit queue and pending persistent Task command survive broker restart',flush=True)
        compose('start','notification-service',capture=True)
        eventually(lambda:any(n['taskId']==task['id'] for n in request('GET','/api/notifications',maria)[0]),seconds=100)
        print('PASS: restarted consumer persists the command after broker restart',flush=True)
    finally:
        compose('start','rabbitmq','notification-service',capture=True)
        cleanup(ids)


if __name__=='__main__':main()
