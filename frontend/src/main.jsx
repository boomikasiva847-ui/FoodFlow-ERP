import React,{useEffect,useState} from 'react';
import {createRoot} from 'react-dom/client';
import {Activity,Boxes,ClipboardList,Factory,FileBarChart,FileText,Home,LogOut,Menu,Package,Settings,ShieldCheck,ShoppingCart,Truck,Users,Wifi,WifiOff,Languages} from 'lucide-react';
import {api,setCredentials,clearCredentials,hasCredentials} from './lib/api';
import Dashboard from './pages/Dashboard';import Orders from './pages/Orders';import Masters from './pages/Masters';import Inventory from './pages/Inventory';import Production from './pages/Production';import Finance from './pages/Finance';import Reports from './pages/Reports';import Field from './pages/Field';import Admin from './pages/Admin';
import './style.css';
const NAV=[
 {id:'dashboard',label:'Dashboard',ta:'முகப்பு',icon:Home,roles:['ADMIN','OWNER','AUDITOR','SALES','PRODUCTION']},
 {id:'orders',label:'Sales orders',ta:'விற்பனை ஆர்டர்கள்',icon:ShoppingCart,roles:['ADMIN','SALES','OWNER','AUDITOR']},
 {id:'masters',label:'Masters & price list',ta:'முதன்மை தரவு',icon:Users,roles:['ADMIN','SALES','OWNER','AUDITOR','PRODUCTION']},
 {id:'inventory',label:'Inventory & purchases',ta:'சரக்கு & கொள்முதல்',icon:Boxes,roles:['ADMIN','PRODUCTION','OWNER','AUDITOR']},
 {id:'production',label:'BOM & production',ta:'உற்பத்தி',icon:Factory,roles:['ADMIN','PRODUCTION','OWNER','AUDITOR']},
 {id:'finance',label:'Invoices & accounts',ta:'பில் & கணக்குகள்',icon:FileText,roles:['ADMIN','OWNER','AUDITOR','SALES']},
 {id:'reports',label:'Audit reports',ta:'தணிக்கை அறிக்கைகள்',icon:FileBarChart,roles:['ADMIN','OWNER','AUDITOR']},
 {id:'field',label:'Field workspace',ta:'விற்பனை களப்பணி',icon:Truck,roles:['SALES','ADMIN','OWNER']},
 {id:'admin',label:'Audit & integrations',ta:'நிர்வாகம்',icon:ShieldCheck,roles:['ADMIN','OWNER','AUDITOR']},
];
function App(){const [user,setUser]=useState(null),[page,setPage]=useState('dashboard'),[toast,setToast]=useState(null),[busy,setBusy]=useState(false),[tamil,setTamil]=useState(false),[mobileOpen,setMobileOpen]=useState(false),[apiOnline,setApiOnline]=useState(true);
 const message=(text,kind='success')=>{setToast({text,kind});window.clearTimeout(message.timer);message.timer=window.setTimeout(()=>setToast(null),5000)};
 useEffect(()=>{if(hasCredentials())api('/me').then(setUser).catch(()=>{clearCredentials();setUser(null)})},[]);
 useEffect(()=>{if('serviceWorker'in navigator)navigator.serviceWorker.register('/service-worker.js').catch(()=>{});const onOnline=()=>setApiOnline(true),onOffline=()=>setApiOnline(false);window.addEventListener('online',onOnline);window.addEventListener('offline',onOffline);return()=>{window.removeEventListener('online',onOnline);window.removeEventListener('offline',onOffline)}},[]);
 const login=async(username,password)=>{setBusy(true);try{setCredentials(username,password);const me=await api('/me');setUser(me);setPage('dashboard');message(`Signed in as ${username}`)}catch(e){clearCredentials();message('Login failed. Check the username and password.','error')}finally{setBusy(false)}};
 const logout=()=>{clearCredentials();setUser(null);setPage('dashboard')};
 if(!user)return <Login onLogin={login} busy={busy} toast={toast}/>;
 const role=user.roles?.find(r=>r.startsWith('ROLE_'))?.replace('ROLE_','')||'USER';const nav=NAV.filter(n=>n.roles.includes(role));
 const content=()=>{const props={role,onMessage:message};switch(page){case'dashboard':return <Dashboard/>;case'orders':return <Orders {...props}/>;case'masters':return <Masters {...props}/>;case'inventory':return <Inventory {...props}/>;case'production':return <Production {...props}/>;case'finance':return <Finance {...props}/>;case'reports':return <Reports {...props}/>;case'field':return <Field {...props}/>;case'admin':return <Admin {...props}/>;default:return <Dashboard/>}};
 return <div className="app-shell"><aside className={`sidebar ${mobileOpen?'open':''}`}><div className="brand"><div className="brand-mark">FF</div><div><b>FoodFlow ERP</b><small>Order-to-Audit Suite</small></div><button className="close-menu" onClick={()=>setMobileOpen(false)}>×</button></div><div className="workspace-label">WORKSPACE</div><nav>{nav.map(n=>{const Icon=n.icon;return <button key={n.id} className={`nav-link ${page===n.id?'active':''}`} onClick={()=>{setPage(n.id);setMobileOpen(false)}}><Icon size={17}/><span>{tamil?n.ta:n.label}</span></button>})}</nav><div className="sidebar-footer"><div className="profile"><span className="profile-avatar">{user.username.slice(0,1).toUpperCase()}</span><div><b>{user.username}</b><small>{role}</small></div></div><button className="nav-link logout" onClick={logout}><LogOut size={17}/><span>Sign out</span></button></div></aside><div className="mobile-shade" onClick={()=>setMobileOpen(false)}></div><main className="main-area"><header className="topbar"><div className="top-left"><button className="menu-button" onClick={()=>setMobileOpen(true)}><Menu size={19}/></button><div><span className="crumb">FOODFLOW / WORKSPACE</span><h1>{NAV.find(n=>n.id===page)?.[tamil?'ta':'label']||'Dashboard'}</h1></div></div><div className="top-actions"><span className={`api-state ${apiOnline?'good':'bad'}`}>{apiOnline?<Wifi size={14}/>:<WifiOff size={14}/>} {apiOnline?'Network available':'Offline mode'}</span><button className="language-toggle" onClick={()=>setTamil(!tamil)} title="Toggle Tamil interface"><Languages size={16}/>{tamil?'English':'தமிழ்'}</button><div className="role-pill">{role}</div></div></header>{toast&&<div className={`toast ${toast.kind}`}><span>{toast.text}</span><button onClick={()=>setToast(null)}>×</button></div>}<div className="content-area">{content()}</div><footer className="app-footer">FoodFlow ERP · Demonstration prototype · Use synthetic data only · Financial and GST settings must be validated before live use</footer></main></div>
}
function Login({onLogin,busy,toast}){
 const [setupRequired,setSetupRequired]=useState(false),[demoAccountsEnabled,setDemoAccountsEnabled]=useState(false),[checkingSetup,setCheckingSetup]=useState(true);
 const [companyName,setCompanyName]=useState(''),[fullName,setFullName]=useState(''),[username,setUsername]=useState(''),[password,setPassword]=useState(''),[confirmPassword,setConfirmPassword]=useState(''),[localError,setLocalError]=useState(''),[creating,setCreating]=useState(false);
 useEffect(()=>{api('/public/setup-status').then(s=>{setSetupRequired(Boolean(s.setupRequired));setDemoAccountsEnabled(Boolean(s.demoAccountsEnabled));}).catch(()=>setLocalError('Cannot connect to the server. Check whether the backend is running.')).finally(()=>setCheckingSetup(false));},[]);
 const submit=async e=>{e.preventDefault();setLocalError('');if(setupRequired){if(password!==confirmPassword){setLocalError('Passwords do not match.');return;}setCreating(true);try{await api('/public/setup',{method:'POST',body:{companyName,fullName,username,password}});onLogin(username,password);}catch(err){setLocalError(err.message);}finally{setCreating(false);}}else onLogin(username,password);};
 if(checkingSetup)return <div className="login-page"><div className="login-card"><div className="login-logo">FF</div><h1>FoodFlow ERP</h1><p className="login-sub">Checking company account setup…</p></div></div>;
 return <div className="login-page"><div className="login-card">
 <div className="login-logo">FF</div><p className="login-kicker">SMALL FOOD MANUFACTURING</p><h1>FoodFlow ERP</h1>
 {setupRequired?<><p className="login-sub">First-time setup: register your company and create its first Administrator account. This account controls access for your employees.</p><form onSubmit={submit}>
 <label className="field"><span>Company / factory name</span><input value={companyName} onChange={e=>setCompanyName(e.target.value)} required placeholder="Example: Sri Lakshmi Foods"/></label>
 <label className="field"><span>Administrator full name</span><input value={fullName} onChange={e=>setFullName(e.target.value)} required placeholder="Your full name"/></label>
 <label className="field"><span>Choose administrator username</span><input value={username} onChange={e=>setUsername(e.target.value)} required minLength={4} maxLength={40} autoComplete="username" placeholder="Example: boomika.admin"/></label>
 <label className="field"><span>Create password (minimum 10 characters)</span><input type="password" value={password} onChange={e=>setPassword(e.target.value)} required minLength={10} autoComplete="new-password"/></label>
 <label className="field"><span>Confirm password</span><input type="password" value={confirmPassword} onChange={e=>setConfirmPassword(e.target.value)} required minLength={10} autoComplete="new-password"/></label>
 <button className="btn primary full" disabled={creating||busy}>{creating?'Creating company account…':'Create company & administrator account'}</button></form></>:<><p className="login-sub">Sign in with the personal account provided by your company's Administrator.</p><form onSubmit={submit}>
 <label className="field"><span>Username</span><input value={username} onChange={e=>setUsername(e.target.value)} autoComplete="username" required/></label>
 <label className="field"><span>Password</span><input type="password" value={password} onChange={e=>setPassword(e.target.value)} autoComplete="current-password" required/></label>
 <button className="btn primary full" disabled={busy}>{busy?'Signing in…':'Sign in'}</button></form>
 {demoAccountsEnabled&&<div className="demo-logins"><b>Demo accounts (demonstration only)</b><span>Admin: admin / admin123</span><span>Salesman A: sales / sales123</span><span>Salesman B: sales2 / sales123</span><span>Production: production / prod123</span><span>Auditor: auditor / audit123</span><span>Owner: owner / owner123</span></div>}
 <div className="notice info" style={{marginTop:16}}>Customers do not use staff login. In this version, the customer contacts the company; Sales staff enter the order. A self-service customer portal is not included.</div></>}
 {(localError||toast)&&<div className={`login-notice ${(localError||toast?.kind==='error')?'error':'success'}`}>{localError||toast?.text}</div>}
 <p className="login-footer">Accounts are stored in the company database. Never share employee passwords.</p></div></div>
}


createRoot(document.getElementById('root')).render(<App/>);
