export type ModuleInfo = { id:string; name:string; description:string; category:string; enabled:boolean };
export type SettingInfo = { id:string; name:string; description:string; type:string; value:any; defaultValue:any; available:boolean; min?:number; max?:number; options?:string[] };
export type WsMessage = { type:string; id?:string; ok?:boolean; data?:any; error?:{code:string;message:string}; event?:string };

export type XrayBlockInfo = { id:string; name:string; visible:boolean; argb:number };

export type WaypointInfo = { id:string; name:string; x:number; y:number; z:number; color:number; visible:boolean };
