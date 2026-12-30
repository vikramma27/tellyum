# Does the company on the plate help? Foods of other tables get less weight when the plate is an Indian meal.
import pickle,sys
from rules import *
CAT={k:v['cat'] for k,v in F.items()}; HOME={'tiffin','curry','rice','bread'}; NOT=set('chicken_fried_rice veg_fried_rice egg_fried_rice bread_white bread_wheat burger_bun naan'.split())
ODD=set('clam_chowder ceviche miso_soup jam milk pasta_cooked tomato_pasta sausage taco_chicken cappuccino coffee_black'.split())
def meal(X,R): return [r[0][0] for (a,q),r in zip(X,R) if q>=.4 and r[0][1]>=.45 and CAT.get(r[0][0]) in HOME and r[0][0] not in NOT]
def shift(P,k=.25,odd=True,side=1.0):
    Q={}
    for n,(X,R) in P.items():
        m=meal(X,R)
        if not m: Q[n]=(X,R); continue
        S=[]
        for r in R:
            s=[(d,p*(k if CAT.get(d)=='western' or odd and d in ODD else 1)) for d,p in r]; s.sort(key=lambda t:-t[1]); S.append(s)
        Q[n]=(X,S)
    return Q
if __name__=='__main__':
    P=pickle.load(open(sys.argv[1] if len(sys.argv)>1 else 'plates.pkl','rb'))
    for low in (0,.15,.25): 
        print(low,'plain',score(P,find=.3,low=low,lowfind=.5))
        for k,o in ((.25,False),(.25,True),(.1,True)): print(low,k,o,score(shift(P,k,o),find=.3,low=low,lowfind=.5))
