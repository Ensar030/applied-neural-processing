"""Statische Prüfung der Guide-Seiten: Links, Item-IDs, Rezept-IDs.
python -I art/check_guide.py <ae2guide dir> <ae2 jar> <src/main/resources>"""
import sys,os,re,zipfile,json
g,ae2jar,res=sys.argv[1:]
def norm(p): return p.replace(os.sep,'/')
z=zipfile.ZipFile(ae2jar); names=set(z.namelist())
lang=json.load(open(os.path.join(res,'assets/aenpu/lang/en_us.json'),encoding='utf-8'))
ours={k.split('.',2)[2] for k in lang if k.startswith(('item.aenpu.','block.aenpu.'))}
ae2ids={n.split('/')[-1][:-5] for n in names if n.startswith('assets/ae2/models/item/')}
rr=os.path.join(res,'data/aenpu/recipe')
recipes={norm(os.path.relpath(os.path.join(d,f),rr))[:-5] for d,_,fs in os.walk(rr) for f in fs}
errs=[]; seen={}
for d,_,fs in os.walk(g):
    for f in fs:
        if not f.endswith('.md'): continue
        p=os.path.join(d,f); s=open(p,encoding='utf-8').read(); rel=norm(os.path.relpath(p,g))
        fm=s.split('---')[1]
        for iid in re.findall(r'^- (\S+:\S+)$',fm,re.M):
            if iid in seen: errs.append(f'{rel}: item_id {iid} also on {seen[iid]}')
            seen[iid]=rel
        for m in re.finditer(r'parent: (\S+)',fm):
            if not os.path.exists(os.path.join(g,m.group(1))): errs.append(f'{rel}: parent {m.group(1)}')
        for i in re.findall(r'<Recipe id="([^"]+)"',s):
            ns,path=i.split(':',1)
            if ns!='aenpu' or path not in recipes: errs.append(f'{rel}: recipe {i}')
        for i in re.findall(r'(?:<(?:ItemLink|ItemImage|BlockImage|RecipeFor) id="|icon: |^- )([^"\s]+)',s,re.M):
            if ':' not in i: errs.append(f'{rel}: no namespace {i}'); continue
            ns,path=i.split(':',1)
            if ns=='aenpu' and path not in ours: errs.append(f'{rel}: id {i}')
            elif ns=='ae2' and path not in ae2ids: errs.append(f'{rel}: ae2 id {i}')
        for l in re.findall(r'\]\(([^)]+)\)',s):
            if l.startswith('http'): continue
            if l.startswith('ae2:'):
                if 'assets/ae2/ae2guide/'+l[4:].split('#')[0] not in names: errs.append(f'{rel}: ae2 link {l}')
            elif not os.path.exists(os.path.normpath(os.path.join(os.path.dirname(p),l.split('#')[0]))): errs.append(f'{rel}: link {l}')
print('\n'.join(errs) or 'all ok'); print('item_ids:',sorted(seen))
print('items without page:',sorted(ours-{k.split(':')[1] for k in seen}))
