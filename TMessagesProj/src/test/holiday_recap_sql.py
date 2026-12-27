import datetime as dt, pathlib, re, sqlite3, xml.etree.ElementTree as ET
from zoneinfo import ZoneInfo

root = pathlib.Path(__file__).resolve().parents[3]
java = root/'TMessagesProj/src/main/java'
storage = (java/'org/telegram/messenger/MessagesStorage.java').read_text()
sources = [java/'com/asteragram/messenger/holiday'/p for p in ('AsteraYearRecap.java','AsteraYearRecapActivity.java','AsteraYearRecapCard.java')]
data = sources[0].read_text()
query = ''.join(re.findall(r'"([^"\n]*)"', data.split('static final String QUERY = ',1)[1].split(';',1)[0]))
schema = re.search(r'"(CREATE TABLE messages_v2\(.*?\))"\)\.stepThis', storage).group(1)
assert 'data' not in query and 'replydata' not in query and 'COUNT(DISTINCT uid)' in query
tests=0
for tz in ('UTC','Asia/Irkutsk','America/New_York','Asia/Tokyo','Europe/Moscow'):
    start=int(dt.datetime(2026,1,1,tzinfo=ZoneInfo(tz)).timestamp())
    end=int(dt.datetime(2027,1,1,tzinfo=ZoneInfo(tz)).timestamp())
    with sqlite3.connect(':memory:') as db:
        db.execute(schema)
        get=lambda: db.execute(query,(start,end,999)).fetchone()
        assert get()==(0,0,0,None,None); tests+=1
        rows=[
            (1,100,start,0,1),
            (2,100,start+1,0,0),
            (3,-200,end-1,0,1),
            (3,-201,start+2,0,0), # same message id in a different chat
            (5,100,start-1,0,1),
            (6,100,end,0,0),
            (7,999,start+10,0,1),
            (8,0x4000000000000000|42,start+10,0,1),
            (9,0x2000000000000000|42,start+10,0,0),
            (-10,100,start+10,0,1),
            (11,100,start+10,1,1),
            (12,100,start+10,2,0),
            (13,100,start+10,0,2),
            (14,0,start+10,0,1),
            (15,101,None,0,1),
            (16,101,start+20,None,1),
            (17,101,start+20,0,None),
        ]
        db.executemany('INSERT INTO messages_v2(mid,uid,date,send_state,out) VALUES(?,?,?,?,?)', rows)
        assert get()==(2,2,3,start,end-1), (tz,get()); tests+=1
        assert db.execute(query,(start,start+2,999)).fetchone()==(1,1,1,start,start+1); tests+=1
        assert db.execute(query,(start,end,100)).fetchone()==(2,1,3,start+2,end-1); tests+=1
res=root/'TMessagesProj/src/main/res'
def localized_values(directory):
    result={}
    for filename in ('astera_holiday_recap.xml','asteragram.xml'):
        file=res/directory/filename
        if file.exists():
            for node in ET.parse(file).getroot():
                name=node.attrib.get('name','')
                if name.startswith('AsteraYearRecap'):
                    assert name not in result, f'duplicate resource: {name}'
                    result[name]=node.text
    return result
eng=localized_values('values')
rus=localized_values('values-ru')
assert set(eng)==set(rus) and len(eng)>=16
for name in eng:
    assert re.findall(r'%\d+\$[sd]',eng[name]) == re.findall(r'%\d+\$[sd]',rus[name])
    assert eng[name] and rus[name]
    tests+=1
assert set(re.findall(r'R\.string\.(AsteraYearRecap\w+)',sources[1].read_text())) <= set(eng)
tests+=1
print(f'{tests} tests passed: actual messages_v2 schema, calendar boundaries, both directions, distinct chats, other accounts/saved, secret/folder exclusion, null/unsent/invalid rows, localization keys/placeholders')
