"""Confirm which German source labels exist in the public OWIS translation cache (keys are djb2 hashes of the German text)."""
import json,sys,itertools
d=json.load(open(sys.argv[1]))
def djb2(s,mode):
    h=5381
    for c in s.encode(mode,'replace'): h=((h*33)+c)&0xffffffff
    return '%08x'%h
base=["Serviceintervall","Service Intervall","Serviceintervalle","Service-Intervall","Service"]
c=set()
for b in base:
    for v in ["zurücksetzen","rücksetzen","ruecksetzen","zuruecksetzen","Rücksetzen","Zurücksetzen","verlängerung","rückstellung"]:
        for s in ["",""," "]: 
            for t in [""," neu","_neu"," Neu"]: c.add(b+s+v+t)
for p in ["SIA","SIA -","SIA-","SIA:"]:
    for x in ["Ölservice","Oelservice","Öl Service","Ölwechsel","Hauptwartung","Zwischenwartung","Inspektion","Rücksetzdaten","Ruecksetzdaten","Rücksetzdatum","Service"]: c.add(p+" "+x); c.add(p+x)
for a in ["Rücksetzdatum","Ruecksetzdatum","Rücksetz-Kilometerstand","Rücksetzkilometerstand","Rücksetz-km","Rücksetz-Kilometer","Rücksetz Kilometerstand","Rücksetz-km-Stand","Rücksetz km","Rücksetzkilometer","Rücksetzdaten","Reset-Kilometerstand","Rücksetz Km-Stand"]:
    c.add(a)
    for x in ["Hauptwartung","Zwischenwartung","Ölservice","Oelservice","Ölstand","Haupt Wartung"]:
        for s in [" ","_"," - "]: c.add(a+s+x)
c|={"Ölservice","Oelservice","Hauptwartung","Zwischenwartung","WIV","Tag","Monat","Jahr","Datum","Kilometerstand","Reserviert","Ölwechsel"}
for s in sorted(c):
    for m in ('utf-8','latin-1'):
        k=djb2(s,m)
        if k in d: print(k,m,repr(s),'->',repr(d[k]))
