#!/usr/bin/env python3
"""OFFLINE decoder, no I/O to any adapter or vehicle.
Given the data bytes of an already recorded service-history reply and what the owner knows (date, km of a past
service), list which date orders and mileage encodings fit. Purpose: settle YMD versus DMY from a READ.
usage: history_decoder.py <hex bytes> <YYYY-MM-DD> [km]      (no arguments = self-test on constructed bytes)"""
import datetime, sys
def dates(b):
    for i in range(len(b)-2):
        x=b[i:i+3]
        for enc,v in (('bin',list(x)),('bcd',[(c>>4)*10+(c&15) if c>>4<10 and c&15<10 else None for c in x])):
            if None in v: continue
            for o,(y,m,d) in (('YMD',v),('DMY',v[::-1])):
                try: yield i,enc,o,datetime.date(2000+y,m,d)
                except ValueError: pass
def kms(b):
    for n in (2,3,4):
        for i in range(len(b)-n+1):
            for e in ('big','little'):
                for s in (1,10,100): yield i,n,e,s,int.from_bytes(b[i:i+n],e)*s
def fit(b,date,km=None):
    return ([x[:3] for x in dates(b) if x[3]==date], [x[:4] for x in kms(b) if km is not None and x[4]//x[3]==km//x[3]])
def selftest():
    D=datetime.date(2019,9,8); K=49001        # published 2014 Cayenne values; the BYTES are constructed, not observed
    a=bytes([19,9,8])+K.to_bytes(3,'big'); b=bytes([8,9,19])+K.to_bytes(3,'big')
    assert (0,'bin','YMD') in fit(a,D,K)[0] and (0,'bin','DMY') not in fit(a,D,K)[0]
    assert (0,'bin','DMY') in fit(b,D,K)[0] and (0,'bin','YMD') not in fit(b,D,K)[0]
    assert (3,3,'big',1) in fit(a,D,K)[1]
    print('self-test passed. Order stays ambiguous only when day == two-digit year.')
    y,m,d=26,12,29; print('2026-12-29 sent as YMD but read as DMY would be stored as',datetime.date(2000+d,m,y))
if __name__=='__main__':
    if len(sys.argv)==1: selftest()
    else: print(fit(bytes.fromhex(sys.argv[1]),datetime.date.fromisoformat(sys.argv[2]),int(sys.argv[3]) if len(sys.argv)>3 else None))
