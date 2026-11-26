from pathlib import Path
from fractions import Fraction
import json,re
root=Path(__file__).resolve().parents[1]
for nome,g in json.loads((root/'evidencias/grafos.json').read_text()).items():
 edges=[(a,b) for a,b,_ in g['edges']]
 dot=(root/f'diagramas/{nome}.dot').read_text()
 assert [(int(a),int(b)) for a,b in re.findall(r'(\d+) -> (\d+)',dot)]==edges
 assert set(re.findall(r'^(\d+) \[',dot,re.M))==set(g['nodes'])
 assert g['N']==len(g['nodes']) and g['E']==len(edges)
 mat=[]
 for p in g['paths']:
  pairs=list(zip(p,p[1:]));assert all(e in edges for e in pairs)
  mat.append([Fraction(pairs.count(e)) for e in edges])
 rank=0
 for c in range(len(edges)):
  pivot=next((i for i in range(rank,len(mat)) if mat[i][c]),None)
  if pivot is None:continue
  mat[rank],mat[pivot]=mat[pivot],mat[rank]
  v=mat[rank][c];mat[rank]=[x/v for x in mat[rank]]
  for i in range(len(mat)):
   if i!=rank:
    v=mat[i][c];mat[i]=[x-v*y for x,y in zip(mat[i],mat[rank])]
  rank+=1
  if rank==len(mat):break
 v=g['E']-g['N']+2*g['P']
 assert rank==v==len(g['paths'])==g['V']
 print(f'{nome}: N={g["N"]}, E={g["E"]}, P=1, V(G)={v}, caminhos={rank}; DOT consistente; PASSOU')
