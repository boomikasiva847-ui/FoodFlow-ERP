import React,{useEffect,useState} from 'react';
import {RefreshCw,ShieldCheck,Settings,Zap,UserPlus,Power} from 'lucide-react';
import {api} from '../lib/api';
import {Button,Field,FormGrid,Panel,Table,Notice} from '../components/UI';

const emptyUser={fullName:'',username:'',role:'SALES',password:''};

export default function Admin({onMessage,role}){
 const [tab,setTab]=useState('audit'),[audit,setAudit]=useState([]),[docs,setDocs]=useState([]),[invoices,setInvoices]=useState([]),[settings,setSettings]=useState({}),[users,setUsers]=useState([]);
 const [invoiceId,setInvoiceId]=useState(''),[vehicle,setVehicle]=useState('TN01AB1234'),[transporter,setTransporter]=useState('Demo Logistics'),[distance,setDistance]=useState('120');
 const [userDraft,setUserDraft]=useState(emptyUser),[userBusy,setUserBusy]=useState(false);
 const load=()=>{
  const requests=[api('/reports/audit'),api('/integrations/electronic-docs'),api('/invoices'),api('/settings')];
  if(role==='ADMIN')requests.push(api('/admin/users'));
  return Promise.all(requests).then(([a,b,c,d,u=[]])=>{setAudit(a);setDocs(b);setInvoices(c);setSettings(d);setUsers(u);if(!invoiceId&&c.length)setInvoiceId(String(c[0].id));}).catch(e=>onMessage(e.message,'error'));
 };
 useEffect(()=>{load();},[]);
 const act=async(path,body)=>{try{const r=await api(path,{method:'POST',body});onMessage(`${r.status||'Document created'} · ${r.warning||r.message||''}`);load();}catch(e){onMessage(e.message,'error');}};
 const createUser=async e=>{e.preventDefault();setUserBusy(true);try{const r=await api('/admin/users',{method:'POST',body:userDraft});onMessage(`${r.message} (${r.username} · ${r.role})`);setUserDraft(emptyUser);await load();}catch(e){onMessage(e.message,'error');}finally{setUserBusy(false);}};
 const toggleUser=async(username,active)=>{try{const r=await api(`/admin/users/${encodeURIComponent(username)}/active`,{method:'PATCH',body:{active}});onMessage(r.message);load();}catch(e){onMessage(e.message,'error');}};
 return <>
  <div className="page-intro"><div><h2>Administration & integrations</h2><p>Manage employee access, review audit history, seller settings and mock electronic documents.</p></div><Button variant="secondary" onClick={load}><RefreshCw size={14}/> Refresh</Button></div>
  <div className="tabs">{[['audit','Audit trail'],...(role==='ADMIN'?[['users','Team accounts'],['integrations','Mock government formats'],['settings','Business settings']]:[])].map(([k,v])=><button className={tab===k?'selected':''} onClick={()=>setTab(k)} key={k}>{v}</button>)}</div>
  {tab==='audit'&&<Panel title="Audit trail" subtitle="Records who performed a transaction, what entity changed and the before/after snapshots."><Table columns={['Time','User','Action','Entity','Entity ID','Before','After']} rows={audit.map(x=>[x.created_at,x.username,x.action,x.entity,x.entity_id,JSON.stringify(x.before_data),JSON.stringify(x.after_data)])}/></Panel>}
  {tab==='users'&&role==='ADMIN'&&<>
   <Notice kind="info">Create a separate account for each employee. Choose the employee's job role; the application uses that role to limit the pages and actions they can access. Passwords are stored as BCrypt hashes and are never displayed in this list.</Notice>
   <Panel title="Create employee account" subtitle="Give each person a unique username and a strong initial password. Share credentials securely. Minimum password length: 10 characters.">
    <form onSubmit={createUser}>
     <FormGrid>
      <Field label="Employee full name" value={userDraft.fullName} onChange={v=>setUserDraft(x=>({...x,fullName:v}))} required placeholder="Employee name"/>
      <Field label="Unique username" value={userDraft.username} onChange={v=>setUserDraft(x=>({...x,username:v}))} required placeholder="Example: arun.sales"/>
      <Field label="Role" value={userDraft.role} onChange={v=>setUserDraft(x=>({...x,role:v}))} options={['SALES','PRODUCTION','AUDITOR','OWNER','ADMIN']}/>
      <Field label="Initial password (10+ characters)" type="password" value={userDraft.password} onChange={v=>setUserDraft(x=>({...x,password:v}))} required placeholder="Create a strong password"/>
     </FormGrid>
     <Button type="submit" disabled={userBusy}><UserPlus size={14}/>{userBusy?'Creating…':'Create account'}</Button>
    </form>
   </Panel>
   <Panel title="Company user directory" subtitle={`${users.length} account(s). Deactivated accounts cannot sign in.`}>
    <Table columns={['Username','Full name','Role','Status','Created by','Action']} rows={users.map(u=>[u.username,u.full_name,u.role,u.active?'ACTIVE':'INACTIVE',u.created_by,<Button key={u.username} variant={u.active?'danger':'secondary'} onClick={()=>toggleUser(u.username,!u.active)}><Power size={12}/>{u.active?'Deactivate':'Activate'}</Button>])}/>
   </Panel>
  </>}
  {tab==='integrations'&&role==='ADMIN'&&<><Notice kind="warning">These are local mock payloads for demonstrating integration boundaries. They do not submit anything to GSTN, an IRP or the e-way bill portal.</Notice><Panel title="Generate mock e-invoice or e-way bill"><FormGrid><Field label="Posted invoice" value={invoiceId} onChange={setInvoiceId} options={[{value:'',label:'Select invoice'},...invoices.map(i=>({value:String(i.id),label:`${i.invoice_no} · ${i.customer}`}))]}/><Field label="Vehicle number" value={vehicle} onChange={setVehicle}/><Field label="Transporter" value={transporter} onChange={setTransporter}/><Field label="Distance km" type="number" value={distance} onChange={setDistance}/></FormGrid><div className="button-row"><Button onClick={()=>act(`/integrations/einvoice/${invoiceId}`,{})} disabled={!invoiceId}><Zap size={14}/> Create mock IRN</Button><Button variant="secondary" onClick={()=>act(`/integrations/ewaybill/${invoiceId}`,{vehicleNo:vehicle,transporter,distanceKm:Number(distance)})} disabled={!invoiceId}>Create mock e-way bill</Button></div></Panel><Panel title="Generated electronic documents"><Table columns={['Type','Reference','Invoice','Status','Created']} rows={docs.map(x=>[x.doc_type,x.reference_no,x.invoice_no,x.status,x.created_at])}/></Panel></>}
  {tab==='settings'&&role==='ADMIN'&&<Panel title="Seller and accounting settings"><form onSubmit={async e=>{e.preventDefault();try{const r=await api('/settings',{method:'PUT',body:settings});onMessage(r.message);load();}catch(e){onMessage(e.message,'error');}}}><FormGrid>{Object.entries(settings).map(([k,v])=><Field key={k} label={k.replaceAll('_',' ')} value={v} onChange={value=>setSettings(x=>({...x,[k]:value}))}/>)}</FormGrid><Button type="submit"><Settings size={14}/> Save settings</Button></form></Panel>}
 </>;
}
