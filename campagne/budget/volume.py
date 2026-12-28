"""Volume de la série J : 5 184 lignes, 46 656 dossiers de dépense, environ 200 000 mouvements sur l'exercice 2027.

Écrit directement en base, à partir de la photo « executoire » : le journal, les compteurs et les pièces se
correspondent au franc près, ce que controler_les_montants() vérifie. Donne la photo « volume ».
"""
from depenses import *

DOSSIERS = 9  # par ligne ; k = 0 : visé seulement, 1 : signé, 2 : liquidé, les autres payés
SQL = """
create temp table p as select e.id exercice, (select id from utilisateurs where username='{csb}') csb, (select id from utilisateurs where username='{agent}') agent, (select id from utilisateurs where username='{duo}') duo,
  (select id from utilisateurs where username='{tres}') tres, (select id from budget_source_financement where libelle='Ressources propres') src from budget_exercice e where annee=2027;
insert into budget_element_programmatique(id,code,libelle,niveau,parent_id,actif,cree_par,cree_le,valide_par,valide_le,version)
  select gen_random_uuid(),'P01.A'||a,'Action de volume '||a,'ACTION',(select id from budget_element_programmatique where code='P01'),true,p.csb,now(),p.csb,now(),0 from generate_series(11,16) a, p;
insert into budget_element_programmatique(id,code,libelle,niveau,parent_id,actif,cree_par,cree_le,valide_par,valide_le,version)
  select gen_random_uuid(),x.code||'.0'||b,'Activité de volume '||b||' de '||x.code,'ACTIVITE',x.id,true,p.csb,now(),p.csb,now(),0 from budget_element_programmatique x, generate_series(1,4) b, p where x.libelle like 'Action de volume%';
insert into budget_element_programmatique(id,code,libelle,niveau,parent_id,actif,cree_par,cree_le,valide_par,valide_le,version)
  select gen_random_uuid(),x.code||'.T0'||t,'Tâche de volume '||t||' de '||x.code,'TACHE',x.id,true,p.csb,now(),p.csb,now(),0 from budget_element_programmatique x, generate_series(1,4) t, p where x.libelle like 'Activité de volume%';
insert into budget_nature(id,code,libelle,section,sens,compte_id,actif,cree_par,cree_le,valide_par,valide_le,version)
  select gen_random_uuid(),'NAT-VOL-'||g,'Nature de volume '||g,'FONCTIONNEMENT','DEPENSE',(select compte_id from budget_nature where libelle='Petit matériel et outillage'),true,p.csb,now(),p.csb,now(),0 from generate_series(1,9) g, p;
create temp table l as select gen_random_uuid() id, s.id structure, e.id element, n.id nature, 20000000::bigint credit, row_number() over () r
  from budget_structure s, budget_element_programmatique e, budget_nature n where e.libelle like 'Tâche de volume%' and n.sens='DEPENSE';
insert into budget_ligne(id,exercice_id,structure_id,element_id,nature_id,source_id,credit_initial,cree_par,cree_le,valide_par,valide_le,version)
  select l.id,p.exercice,structure,element,nature,p.src,credit,p.csb,'2026-12-28',p.csb,'2026-12-28',0 from l,p;
create temp table o as select gen_random_uuid() id;
insert into budget_operation(id,cle_idempotence,type,exercice_id,module_origine,type_piece,reference_piece,date_operation,empreinte,auteur,enregistre_le)
  select o.id,'OUVERTURE:VOLUME','OUVERTURE',p.exercice,'BUDGET','DECISION_EXECUTOIRE','DG-VOLUME','2027-01-01','volume',p.csb,'2027-01-01' from o,p;
insert into budget_mouvement(id,operation_id,rang,ligne_id,type,montant,operation_origine_id,disponible_apres) select gen_random_uuid(),o.id,r,l.id,'OUVERTURE',credit,o.id,credit from l,o;
create temp table d as select l.id ligne, l.structure, l.credit, k, gen_random_uuid() v, gen_random_uuid() e, gen_random_uuid() q, gen_random_uuid() y, gen_random_uuid() ov, gen_random_uuid() oe, gen_random_uuid() oq, gen_random_uuid() oy,
  (20000*(1+(l.r*7+k*13)%60))::bigint m, timestamptz '2027-01-05 09:00' + (((l.r*31+k*41)%320)||' days')::interval + ((l.r%480)||' minutes')::interval j, lpad(row_number() over (order by l.r,k)::text,6,'0') no
  from l, generate_series(0,{d}-1) k;
create index on d(ligne); analyze d;
insert into budget_visa(id,numero,exercice_id,structure_id,type_depense,module_origine,reference_piece,objet,montant,etat,demandeur,demande_le,vise_par,vise_le,engagement_id,version)
  select v,'VB-2027-V-'||no,p.exercice,structure,'ACQUISITION','BUDGET','DA-V-'||no,'Achat de volume '||no,m,case when k=0 then 'VISE' else 'CONSOMME' end,p.agent,j,p.csb,j,case when k>0 then e end,1 from d,p;
insert into budget_visa_imputation select v,0,ligne,m from d;
insert into budget_engagement(id,numero,exercice_id,structure_id,type_depense,tranche,support,circuit,objet,beneficiaire,reference_piece,montant,montant_liquide,montant_paye,montant_desengage,visa_id,etat,cycle,etabli_par,etabli_le,signe_par,signe_le,transmis_finances_le,version)
  select e,'BE-2027-V-'||no,p.exercice,structure,'ACQUISITION','TROIS_PRO_FORMA','BON_ENGAGEMENT','UNITE','Achat de volume '||no,'Fournisseur '||(k*37%90),'DA-V-'||no,m,case when k>1 then m else 0 end,case when k>2 then m else 0 end,0,v,case k when 1 then 'SIGNE' when 2 then 'LIQUIDE' else 'PAYE' end,1,p.csb,j+interval '1 day',p.duo,j+interval '1 day',j+interval '1 day',4 from d,p where k>0;
insert into budget_engagement_imputation select e,0,ligne,m from d where k>0;
insert into budget_engagement_signature(id,engagement_id,cycle,etape,decision,acteur,le) select gen_random_uuid(),e,1,x.etape,x.decision,case when x.etape='DUO' then p.duo else p.csb end,j+interval '1 day' from d,p,(values ('SERVICE','TRANSMIS'),('DUO','SIGNE')) x(etape,decision) where k>0;
insert into budget_liquidation(id,numero,engagement_id,type,etat,reference_facture,date_facture,montant_facture,montant,montant_en_attente,definitive,prononce_par,prononce_le,version)
  select q,'LIQ-2027-V-'||no,e,'FACTURE','PRONONCEE','F-V-'||no,(j+interval '2 days')::date,m,m,0,false,p.duo,j+interval '2 days',0 from d,p where k>1;
insert into budget_liquidation_imputation select q,0,ligne,m from d where k>1;
insert into budget_paiement(id,cle,engagement_id,montant,date_paiement,mode,reference,constate_par,constate_le) select y,'PV-'||no,e,m,(j+interval '3 days')::date,'VIREMENT','VIR-V-'||no,p.tres,j+interval '3 days' from d,p where k>2;
insert into budget_operation(id,cle_idempotence,type,exercice_id,module_origine,type_piece,reference_piece,operation_origine_id,date_operation,empreinte,auteur,enregistre_le)
  select x.id,x.cle,x.type,p.exercice,x.module,x.piece,x.ref,x.origine,x.j::date,'volume',x.qui,x.j from p, lateral (
    select ov id,'VISA:'||v cle,'MISE_DE_COTE' type,'BUDGET' module,'VISA' piece,'VB-2027-V-'||no ref,null::uuid origine,j,p.csb qui from d
    union all select oe,'BE:'||e,'ENGAGEMENT','BUDGET','BON_ENGAGEMENT','BE-2027-V-'||no,ov,j+interval '1 day',p.csb from d where k>0
    union all select oq,'LIQ:'||q,'LIQUIDATION','BUDGET','LIQUIDATION','LIQ-2027-V-'||no,oe,j+interval '2 days',p.duo from d where k>1
    union all select oy,'PAIEMENT:'||y,'PAIEMENT','TRESORERIE','VIREMENT','VIR-V-'||no,oe,j+interval '3 days',p.tres from d where k>2) x order by x.j;
create temp table c as select d.*, credit-sum(m) over (partition by ligne order by j,k) reste from d;
insert into budget_mouvement(id,operation_id,rang,ligne_id,type,montant,operation_origine_id,disponible_apres)
  select gen_random_uuid(),ov,0,ligne,'MISE_DE_COTE',m,ov,reste from c union all select gen_random_uuid(),oe,0,ligne,'LIBERATION',-m,ov,reste+m from c where k>0 union all select gen_random_uuid(),oe,1,ligne,'ENGAGEMENT',m,oe,reste from c where k>0
  union all select gen_random_uuid(),oq,0,ligne,'LIQUIDATION',m,oe,reste from c where k>1 union all select gen_random_uuid(),oy,0,ligne,'PAIEMENT',m,oe,reste from c where k>2;
insert into budget_ligne_situation(ligne_id,credit_ouvert,mis_de_cote,engage,liquide,paye,realise)
  select ligne,max(credit),sum(m) filter (where k=0),sum(m) filter (where k>0),sum(m) filter (where k>1),sum(m) filter (where k>2),0 from d group by ligne;
create temp table r as select gen_random_uuid() id, gen_random_uuid() op, b.id ligne, b.structure_id, b.nature_id, (50000*(1+g%40))::bigint m, date '2027-01-04'+(g%325)::int j, g from budget_ligne b join budget_nature n on n.id=b.nature_id, p, generate_series(1,1500) g where n.sens='RECETTE' and b.exercice_id=p.exercice;
insert into budget_encaissement(id,cle,montant,date_encaissement,lieu,reference,structure_id,nature_id,etat,ligne_id,imputations,impute_par,impute_le,constate_par,constate_le,version) select r.id,'EV-'||r.id,m,j,'CAISSE_A','Q-V-'||g,structure_id,nature_id,'IMPUTE',ligne,1,p.csb,j,p.csb,j,1 from r,p;
insert into budget_operation(id,cle_idempotence,type,exercice_id,module_origine,type_piece,reference_piece,date_operation,empreinte,auteur,enregistre_le) select op,'ENCAISSEMENT:'||r.id||':1','RECETTE',p.exercice,'TRESORERIE','ENCAISSEMENT','Q-V-'||g,j,'volume',p.csb,j from r,p order by j;
insert into budget_mouvement(id,operation_id,rang,ligne_id,type,montant,operation_origine_id,disponible_apres) select gen_random_uuid(),op,0,ligne,'RECETTE',m,op,0 from r;
insert into budget_ligne_situation(ligne_id,credit_ouvert,realise) select ligne,0,sum(m) from r group by ligne on conflict (ligne_id) do update set realise=budget_ligne_situation.realise+excluded.realise;
"""


def remplir():
    d = time.time(); psql(SQL.format(d=DOSSIERS, csb=c('CSB').identifiant, agent=c('AGENT').identifiant, duo=c('DUO').identifiant, tres=c('TRESORERIE').identifiant))
    psql('vacuum analyze'); controler_les_montants()
    print({t: int(un(f'select count(*) from budget_{t}')) for t in ('ligne', 'visa', 'engagement', 'liquidation', 'paiement', 'operation', 'mouvement', 'encaissement')}, f'{time.time() - d:.0f} s')


if __name__ == '__main__': horloge(); rendre('executoire'); remplir(); photo('volume')
