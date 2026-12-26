import gzip,sys
p=sys.argv[1]; b=bytearray(gzip.open(p).read())
k=b'\x01\x00\x0dallowCommands'; i=b.find(k)
if i<0: sys.exit('no allowCommands tag')
b[i+len(k)]=1; gzip.open(p,'wb').write(bytes(b)); print('cheats on')
