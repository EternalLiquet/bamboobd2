"""Recover exact German labels for the oil/inspection fields from djb2 keys in the public OWIS translation cache."""
import json,sys,itertools
d=json.load(open(sys.argv[1]))
def dj(s):
    h=5381
    for c in s.encode('latin-1','replace'): h=(h*33+c)&0xffffffff
    return '%08x'%h
want=[(k,v) for k,v in d.items() if v in ("SIA reset dates","Reset Data","Reset Mileage Main Main Maintenance","Reset date oil level","Oil service","Oil service time","Oil service route","Reset date Main maintenance","Maintenance data","Maintenance services","SIA","KM stand last service","KM stand at last service","Date of last service month","Date of last service year","Mileage since last oil service","Odometer difference since last oil service","Route to the next oil service","Time until the next oil service","Service interval type","Service interval distance (km)","Service interval Time (days)","Main inspection","Writing maintenance history","Maintenance history","SIA - intermediate maintenance","Mileage last reset","Prefer inspection distance mi","Pre-inspection distance km","Inspection Time Advance","Reset daily mileage button")]
for k,v in want: print('target',k,v)
R=["Rücksetz","Rueckset","Ruecksetz","Reset","RÜCKSETZ","Rückstell"]; M=["-Kilometerstand","kilometerstand"," Kilometerstand","-Datum","datum"," Datum","daten","-Daten"," Daten","-km-Stand","-KM-Stand","-KM Stand"]
K=["Hauptwartung","Haupt-Wartung","Haupt Wartung","Haupwartung","Hauptwartung Haupt","Ölservice","Öl-Service","Öl Service","Ölwechsel","Oelservice","Öl","Ölstand","Zwischenwartung","Zwischen-Wartung","Wartung","Inspektion","Service"]
S=[""," ","-"," - ","_"," / "," (",": "]; E=["",")"," (Haupt)"]
c=set()
for r,m in itertools.product(R,M):
    c.add(r+m)
    for s,k,e in itertools.product(S,K,E): c.add(r+m+s+k+e)
P=["SIA","SIA -","SIA-","SIA Service","Service"]
X=["Rücksetzdaten","Rücksetz-Daten","Rücksetz Daten","Rücksetzdatum","Zwischenwartung","Zwischenservice","Ölservice","Daten","Reset Daten","Resetdaten"]
for p,x in itertools.product(P,X): c|={p+" "+x,p+x,p+" - "+x}
W=["Ölservice","Öl-Service","Öl Service","Ölwechsel Service","Zeit Ölservice","Ölservice Zeit","Ölservice-Zeit","Strecke Ölservice","Ölservice Strecke","Ölservice-Strecke","Ölserviceweg","Weg Ölservice","Ölservicezeit",
"Strecke bis zum nächsten Ölservice","Zeit bis zum nächsten Ölservice","Weg bis zum nächsten Ölservice","Wartungsdaten","Wartungsdienste","Wartungshistorie","Wartungshistorie schreiben","KM-Stand letzter Service","KM Stand letzter Service","KM-Stand bei letztem Service","KM Stand bei letztem Service","Datum letzter Service Monat","Datum letzter Service Jahr","Datum des letzten Service Monat","Datum des letzten Service Jahr","Serviceintervall-Typ","Serviceintervalltyp","Serviceintervall Typ","Serviceintervall Strecke (km)","Serviceintervall Zeit (Tage)","Serviceintervall-Strecke","Serviceintervall-Zeit","Serviceintervall Zeit","Serviceintervallzeit","Kilometerstand seit letztem Ölservice","Laufleistung seit letztem Ölservice","Hauptinspektion","Kilometerstand letzter Reset","Vorwarnung Inspektion km","SIA"]
c|=set(W)
tk={k for k,_ in want}
seen={}
for s in c:
    h=dj(s)
    if h in d: seen[h]=s
for h,s in sorted(seen.items(),key=lambda x:x[1]): print('MATCH' if h in tk else 'match',h,repr(s),'->',d[h])
