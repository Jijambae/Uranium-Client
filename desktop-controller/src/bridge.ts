import type { ModuleInfo, SettingInfo, WsMessage, XrayBlockInfo, WaypointInfo } from "./types";
type Listener=(message:WsMessage)=>void;
export class MinecraftBridge {
  private socket:WebSocket|null=null; private listeners=new Set<Listener>(); private seq=0; private pending=new Map<string,{resolve:(v:any)=>void;reject:(e:Error)=>void;timer:number}>();
  get connected(){return this.socket?.readyState===WebSocket.OPEN}
  subscribe(listener:Listener){this.listeners.add(listener);return()=>{this.listeners.delete(listener)}}
  private emit(message:WsMessage){this.listeners.forEach(fn=>fn(message))}
  async connect(url:string,token:string){
    if(this.socket) this.disconnect();
    return new Promise<void>((resolve,reject)=>{
      const ws=new WebSocket(url); this.socket=ws; let settled=false;
      ws.onopen=()=>{this.request("auth",{token}).then(()=>{settled=true;resolve()}).catch(e=>{settled=true;reject(e);ws.close()})};
      ws.onmessage=(event)=>{try{const msg=JSON.parse(String(event.data)) as WsMessage; if(msg.type==="response"&&msg.id&&this.pending.has(msg.id)){const p=this.pending.get(msg.id)!;clearTimeout(p.timer);this.pending.delete(msg.id);msg.ok?p.resolve(msg.data):p.reject(new Error(msg.error?.message||"Request rejected"));} this.emit(msg);}catch{this.emit({type:"error",error:{code:"invalid_json",message:"Получен некорректный JSON"}})}};
      ws.onerror=()=>{if(!settled){settled=true;reject(new Error("Не удалось подключиться к WebSocket"))} this.emit({type:"error",error:{code:"socket_error",message:"Ошибка WebSocket-соединения"}})};
      ws.onclose=()=>{this.pending.forEach(p=>{clearTimeout(p.timer);p.reject(new Error("Соединение закрыто"))});this.pending.clear();this.emit({type:"disconnected"});if(!settled){settled=true;reject(new Error("Сервер закрыл соединение до авторизации"))}};
    });
  }
  disconnect(){this.socket?.close();this.socket=null}
  request(type:string,payload:Record<string,unknown>={}){return new Promise<any>((resolve,reject)=>{if(!this.connected){reject(new Error("Нет соединения с Minecraft"));return;}const id=`ui-${++this.seq}`;const timer=window.setTimeout(()=>{this.pending.delete(id);reject(new Error("Истекло время ожидания ответа"))},10000);this.pending.set(id,{resolve,reject,timer});this.socket!.send(JSON.stringify({id,type,...payload}));});}
  async getState():Promise<ModuleInfo[]>{const data=await this.request("get_state");return data.modules||[]}
  async getSettings(moduleId:string):Promise<SettingInfo[]>{const data=await this.request("get_settings",{moduleId});return data.settings||[]}
  setModule(moduleId:string,enabled:boolean){return this.request("set_module",{moduleId,enabled})}
  setSetting(moduleId:string,settingId:string,value:any){return this.request("set_setting",{moduleId,settingId,value})}
  async searchXrayBlocks(query:string):Promise<XrayBlockInfo[]>{const data=await this.request("search_xray_blocks",{query});return data.blocks||[]}
  setXrayBlock(blockId:string,visible:boolean,argb?:number){return this.request("set_xray_block",{blockId,visible,...(argb===undefined?{}:{argb})})}
  async getWaypoints():Promise<{serverLabel:string;dimensionLabel:string;waypoints:WaypointInfo[];selectedId?:string}>{return this.request("get_waypoints")}
  async addWaypoint(name:string):Promise<WaypointInfo>{const data=await this.request("add_waypoint",{name});return data.waypoint}
  selectWaypoint(waypointId:string){return this.request("select_waypoint",{waypointId})}
  clearWaypointSelection(){return this.request("clear_waypoint_selection")}
  async toggleWaypointVisibility(waypointId:string):Promise<WaypointInfo>{const data=await this.request("toggle_waypoint_visibility",{waypointId});return data.waypoint}
  deleteWaypoint(waypointId:string){return this.request("delete_waypoint",{waypointId})}

}
