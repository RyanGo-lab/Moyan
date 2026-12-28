#version 300 es
precision highp float;
in vec3 hair;
in vec2 pos;
uniform vec3 tone;
uniform float nibWidth,rinse;
uniform vec4 meta;
uniform sampler2D pulp;
uniform int singleCoat;
uniform int pass,modern,finishKind;
// Signed distance across the ribbon gives a continuous curved surface.
// Use document-space directions so lighting survives replay and export.
vec3 inkTone(float grain){
 if(finishKind==0)return tone;
 if(finishKind==12){
   // Bright pressed gold leaf. Broad, irregular reflections are anchored to the sheet.
   vec2 q=pos/vec2(193.,147.);
   float fold=sin(q.y*4.2+.74*sin(q.x*3.2)+q.x*.87);
   float sheen=.5+.5*sin(q.y*8.7+1.26*fold+.53*cos(q.x*5.3));
   float dust=texture(pulp,pos/97.).r;
   float spark=smoothstep(.56,.68,dust)*smoothstep(.46,.55,grain);
   float shine=smoothstep(.28,.95,sheen+.09*fold);
   vec3 foil=mix(vec3(.982,.765,.185),vec3(1.,.912,.335),.58+.38*fold);
   foil=mix(foil,vec3(1.,.988,.672),shine*.93);
   return clamp(foil+vec3(.04,.11,.22)*(dust-.5)+spark*vec3(.04,.09,.29),0.,1.);
 }
 float u=clamp(hair.x,-1.,1.);
 vec2 slope=vec2(dFdx(hair.x),dFdy(hair.x));
 vec2 side=slope*inversesqrt(max(dot(slope,slope),1e-12));
 float crown=sqrt(max(0.,1.-u*u));
 vec3 norm=vec3(side*u,crown);
 float facing=max(0.,dot(norm,normalize(vec3(-.42,-.64,.87))));
 float gloss=max(0.,dot(norm,normalize(vec3(-.21,-.35,1.))));
 vec3 base=tone;
 if(finishKind>=6){
   // A split load of two pigments, not a lit cylinder. At small sizes the
   // broad waves survive while sub-pixel hair lines fade out.
   vec3 light=vec3(1.,.927,.956);
   if(finishKind==7) light=vec3(.13,.72,.65);
   if(finishKind==8) light=vec3(1.,.745,.36);
   if(finishKind==9) light=vec3(.73,.84,.48);
   if(finishKind==10)light=vec3(.86,.65,.88);
   if(finishKind==11)light=vec3(.64,.79,.94);
   vec2 q=pos/clamp(nibWidth,10.,215.);
   float wave=dot(q,vec2(.99,.78))+.67*sin(q.y*.61-q.x*.43)+.14*sin(q.x*3.2+q.y*.4);
   float pool=.5+.5*sin(wave+.035*u);
   float thread=sin(34.*u+.48*sin(8.*u)+wave*.27)*(1.-smoothstep(.028,.17,fwidth(u)));
   float mixDye=.04+.92*smoothstep(-.065,1.05,pool+.009*thread);
   return clamp(mix(base,light,mixDye)+.016*thread+.115*(grain-.5),0.,1.);
 }
 if(finishKind==4){
   // Blended white and rose on one tuft, with narrow, curved bristle tracks.
   float t=dot(pos,vec2(.005,-.006))+.38*sin(pos.x*.015)+u*.41;
   float streak=sin(47.*u+t+1.3*sin(13.*u))*.5+.5;
   float silk=smoothstep(-.78,1.31,sin(t)*.67+facing*.31+.15*streak);
   vec3 dye=mix(base*vec3(.95,.74,.88),vec3(.98,.893,.938),silk);
   dye+=.019*streak+.38*(grain-.5)+.038*pow(gloss,12.);
   return clamp(dye*(.93+.07*crown),0.,1.);
 }
 if(finishKind==5){
   // Spatial pigment pools and fine mica, anchored to the paper for replay.
   vec2 q=pos*.009;
   float tide=.5+.5*sin(q.x*.81+q.y*.53+.64*sin(q.y*1.76)+.35*u);
   vec3 pool=mix(vec3(.028,.145,.365),base,.42+.58*tide);
   pool=mix(pool,vec3(.012,.593,.569),smoothstep(.79,1.,tide)*(.17+.51*crown));
   float dust=texture(pulp,pos/157.).r;
   float mica=smoothstep(.55,.615,dust)*smoothstep(.47,.54,grain);
   float flash=pow(gloss,22.)*(.35+.65*tide);
   return clamp(pool*(.72+.34*crown+.13*facing)+vec3(.63,.92,1.)*(.68*mica+.13*flash+.16*(grain-.48)),0.,1.);
 }
 if(finishKind==3){
   float t=dot(pos,vec2(.007,.009));
   vec3 silk=.55+.44*cos(vec3(t,t-2.0944,t+2.0944));
   base=mix(base,silk,.74);
 }
 vec3 spec=vec3(1.,.97,.88);
 if(finishKind==2){
   float band=smoothstep(.58,.94,gloss);
   return clamp(base*(.38+facing*.75)+spec*(.47*pow(gloss,34.)+.13*band+(grain-.5)*.14),0.,1.);
 }
 return clamp(base*(.36+.77*facing)+spec*(.32*pow(gloss,18.)+.048*crown),0.,1.);
}
out vec4 pixel;
void main(){
 float n=texture(pulp,pos/672.).r;
 float feather=modern>=2 ? clamp(1.-fwidth(hair.x),.84,.994) : (modern==1?.84:.63);
 // A translucent rim must not claim stencil ownership before the body arrives.
 float rim=1.-smoothstep(feather,1.,abs(hair.x));
 if(singleCoat==1){
   if(rim<.5)discard;
   rim=1.;
 }
 float a=hair.y*rim*smoothstep(hair.z*.82-.06,hair.z+.22,n+.13);
 if(modern==3){
   // Finer paper fibres interrupt the margins first. The central film stays
   // connected on a loaded tip. Noise follows paper, never the display zoom.
   float edge=abs(hair.x);
   float pulpFine=texture(pulp,pos/209.).r;
   float dry=smoothstep(.085,.44,hair.z);
   float broken=smoothstep(.54,1.,edge)*(singleCoat==1 ? dry*.46 : .08+dry*.38);
   float fibres=(pulpFine-.5)*1.62+(n-.5)*1.18;
   float coverage=smoothstep(-.19,.14,fibres+.32-dry*.31-broken);
   a*=mix(1.,coverage,clamp(dry+.65*broken,0.,1.));
 }else if(modern==2){
   // Break up a dry edge into short paper-dependent gaps. A single swept
   // surface keeps wet strokes continuous without parallel bristle ribbons.
   float dry=smoothstep(.07,.43,hair.z);
   float edge=abs(hair.x);
   float v=hair.x+dot(pos,vec2(.00019,-.00027));
   float filament=sin(119.*v+1.4*sin(21.*v))*.13+sin(207.*v)*.08;
   float speck=texture(pulp,pos/235.).r;
   float scatter=(speck-.5)*1.75+(n-.5)*1.35+filament;
   a*=mix(1.,smoothstep(-.31,.07,scatter+.26-dry*.32-edge*.11),dry);
 }
 vec3 dye=pass==0?inkTone(n):tone;
 if(rinse>0.){
   // Pigment separates towards the wet edge. Dilute the mixed colour,
   // including BOTH sides of a split load, in document coordinates.
   float edge=smoothstep(.46,.94,abs(hair.x));
   float cloud=texture(pulp,pos/1140.).r-.5;
   float wet=clamp(rinse*(.94-.29*edge+.42*cloud),0.,1.);
   float luma=dot(dye,vec3(.23,.67,.10));
   dye=mix(dye,vec3(luma)*vec3(.93,.99,1.),.32*wet);
   dye=mix(dye,vec3(.85,.893,.875),wet*(.47+.28*cloud));
   a*=1.-wet*.25;
 }
 if(a<.01)discard;
 pixel=pass==0?vec4(dye*a,a):vec4(meta.xyz,meta.w*a);
}
