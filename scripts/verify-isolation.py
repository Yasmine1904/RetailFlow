"""Verify real service logins and cross-database denial, without printing passwords."""
import subprocess
from retailflow import ROOT, compose

services=['auth','task','notification','activity']
for service in services:
    own='retailflow_'+service
    prefix=f'PGPASSWORD="${service.upper()}_DB_PASSWORD" psql -h 127.0.0.1 -U {own}'
    checks=[(own,True),*[(f'retailflow_{other}',False) for other in services if other!=service],('postgres',False)]
    for database,allowed in checks:
        command=prefix+f' -d {database} -c "SELECT 1"'
        result=subprocess.run(['docker','compose','--project-directory',str(ROOT),'--project-name','retailflow','exec','-T','postgres','sh','-c',command],
                              cwd=ROOT,capture_output=True,text=True,timeout=20)
        if allowed:
            assert result.returncode==0,f'{service} could not access its own database'
        else:
            assert result.returncode!=0 and 'permission denied for database' in result.stderr,f'{service} cross-database isolation failed for {database}'
    print(f'PASS: {service} login accesses its own database; cross-database and maintenance access denied')
flags=compose('exec','-T','postgres','psql','-U','retailflow_admin','-d','postgres','-Atc',
              "SELECT count(*) FROM pg_roles WHERE rolname IN ('retailflow_auth','retailflow_task','retailflow_notification','retailflow_activity') AND (rolsuper OR rolcreatedb OR rolcreaterole)",capture=True)
assert flags=='0','A service role has elevated database privileges'
print('PASS: all four service roles lack superuser, CREATEDB and CREATEROLE')
